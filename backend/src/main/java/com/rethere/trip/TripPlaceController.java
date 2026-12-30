package com.rethere.trip;

import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 여행에 담고, 고치고, 뺀다. 참여한 일행이면 누구나 한다. 담은 것은 GET /api/trips/{번호}가 준다. */
@RestController
@RequestMapping("/api/trips/{tripId}/places")
class TripPlaceController {

    static final int NAME_MAX = 30;
    static final int MEMO_MAX = 60;
    private static final Set<String> KINDS = Set.of("LODGING", "MEAL", "ETC");

    private final JdbcClient jdbc;
    private final TripLock lock;
    private final PlaceRepository places;
    private final TripPlaces tripPlaces;
    private final TripEvents events;
    private final TripChanges changes;

    TripPlaceController(JdbcClient jdbc, TripLock lock, PlaceRepository places, TripPlaces tripPlaces,
            TripEvents events, TripChanges changes) {
        this.jdbc = jdbc;
        this.lock = lock;
        this.places = places;
        this.tripPlaces = tripPlaces;
        this.events = events;
        this.changes = changes;
    }

    /**
     * 촬영지면 placeId를, 아니면 name과 kind를 보낸다. day(며칠째), time("09:30"), memo는 비울 수 있다.
     * 그날의 맨 뒤에 넣는다. 담을 수 없는 장소면 409다. 숨긴 장소인지 없는 번호인지는 알리지 않는다.
     * 쉬는 날이거나 사유지, 통제면 담지 않고 422와 경고를 준다. confirmed에 true를 보내면 담는다.
     */
    @PostMapping
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResponseEntity<?> add(@PathVariable int tripId, @RequestBody Map<String, Object> body) {
        int me = lock.requireMember(tripId);
        Integer day = day(tripId, body.get("day"));
        String time = time(body.get("time"));
        String memo = text(body.get("memo"), MEMO_MAX, "메모는 60자까지다");
        String name = text(body.get("name"), NAME_MAX, "이름은 1자부터 30자까지다");
        Object kind = body.get("kind");
        Object placeId = body.get("placeId");
        if (placeId == null ? name == null || !(kind instanceof String k && KINDS.contains(k))
                : !(placeId instanceof Integer) || name != null || kind != null) {
            throw bad("장소 번호만 보내거나, 이름과 종류를 함께 보낸다");
        }
        // 노출은 "보임"인데 현재 상태가 "없어짐"인 곳도 담지 않는다
        boolean confirmed = false;
        if (placeId != null) {
            Place place = places.findVisible((Integer) placeId)
                    .filter(p -> p.isAddable() && p.getVisitState() != Place.VisitState.GONE)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "담을 수 없는 장소다"));
            List<TripPlaces.Warning> warnings = TripPlaces.warnings(place, date(tripId, day));
            confirmed = !warnings.isEmpty() && Boolean.TRUE.equals(body.get("confirmed"));
            if (!warnings.isEmpty() && !confirmed) {
                return ResponseEntity.unprocessableContent().body(new Warned(warnings));
            }
        }
        int id = jdbc.sql("""
                INSERT INTO trip_places (trip_id, day, position, visit_time, place_id, name, kind, memo, warning_checked)
                SELECT :trip, :day::int, COALESCE(MAX(position), 0) + 1, :time::time, :place::int, :name, :kind, :memo, :confirmed
                FROM trip_places WHERE trip_id = :trip AND day IS NOT DISTINCT FROM :day::int
                RETURNING id
                """).param("trip", tripId).param("day", day).param("time", time).param("place", placeId)
                .param("name", name).param("kind", kind).param("memo", memo).param("confirmed", confirmed)
                .query(Integer.class).single();
        events.edited(tripId, me);
        changes.record(tripId, me, TripChanges.Area.PLAN, TripChanges.Action.ADDED);
        return ResponseEntity.status(HttpStatus.CREATED).body(item(tripId, id));
    }

    private record Saved(Integer day, String time, Integer placeId, String name, String kind, String memo,
            boolean warningChecked) {
    }

    /** 담거나 옮기지 않았다. 경고를 보여주고 다시 묻는다. */
    private record Warned(List<TripPlaces.Warning> warnings) {
    }

    /**
     * 보낸 칸만 고친다. day, time, memo는 null을 보내면 비운다. name과 kind는 촬영지가 아닌 것만 고친다.
     * order는 그날의 몇 번째인지다. 1부터이고, 끝을 넘으면 맨 뒤다. order 없이 날짜를 옮기면 옮긴 날의 맨 뒤에 넣는다.
     * 쉬는 날로 옮기면 고치지 않고 422와 경고를 준다. confirmed에 true를 보내면 옮긴다. confirmed만 보내면 경고를 확인했다고 적는다.
     */
    @PatchMapping("/{id}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResponseEntity<?> update(@PathVariable int tripId, @PathVariable int id,
            @RequestBody Map<String, Object> body) {
        int me = lock.requireMember(tripId);
        Saved old = jdbc.sql("""
                SELECT day, to_char(visit_time, 'HH24:MI') AS time, place_id, name, kind, memo, warning_checked
                FROM trip_places WHERE id = ? AND trip_id = ?
                """).params(id, tripId).query(Saved.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Integer day = body.containsKey("day") ? day(tripId, body.get("day")) : old.day();
        String time = body.containsKey("time") ? time(body.get("time")) : old.time();
        String memo = body.containsKey("memo") ? text(body.get("memo"), MEMO_MAX, "메모는 60자까지다") : old.memo();
        String name = body.containsKey("name") ? text(body.get("name"), NAME_MAX, "이름은 1자부터 30자까지다") : old.name();
        Object kind = body.containsKey("kind") ? body.get("kind") : old.kind();
        if (old.placeId() != null ? body.containsKey("name") || body.containsKey("kind")
                : name == null || !(kind instanceof String k && KINDS.contains(k))) {
            throw bad("촬영지의 이름과 종류는 고칠 수 없고, 촬영지가 아니면 둘 다 있어야 한다");
        }
        Object order = body.get("order");
        if (body.containsKey("order") && !(order instanceof Integer o && o >= 1)) {
            throw bad("순서는 1부터다");
        }
        boolean moved = !Objects.equals(day, old.day());
        boolean confirmed = Boolean.TRUE.equals(body.get("confirmed"));
        List<TripPlaces.Warning> warnings = old.placeId() == null ? List.of() : places.findVisible(old.placeId())
                .map(p -> TripPlaces.warnings(p, date(tripId, day))).orElse(List.of());
        // 사유지와 통제는 담을 때 물었고 날짜와 상관없어서 옮길 때 다시 묻지 않는다
        if (moved && !confirmed && warnings.contains(TripPlaces.Warning.CLOSED)) {
            return ResponseEntity.unprocessableContent().body(new Warned(warnings));
        }
        boolean checked = !warnings.isEmpty() && (confirmed || old.warningChecked());
        jdbc.sql("""
                UPDATE trip_places SET day = :day::int, visit_time = :time::time, name = :name, kind = :kind, memo = :memo,
                       warning_checked = :checked
                WHERE id = :id
                """).param("day", day).param("time", time).param("name", name).param("kind", kind).param("memo", memo)
                .param("checked", checked).param("id", id).update();
        if (order != null || moved) {
            move(tripId, id, day, order == null ? Integer.MAX_VALUE : (Integer) order);
        }
        events.edited(tripId, me);
        changes.record(tripId, me, TripChanges.Area.PLAN, TripChanges.Action.EDITED);
        return ResponseEntity.ok(item(tripId, id));
    }

    private TripPlaces.Item item(int tripId, int id) {
        return tripPlaces.of(tripId).stream().filter(i -> i.id() == id).findFirst().orElseThrow();
    }

    private LocalDate date(int tripId, Integer day) {
        return day == null ? null : jdbc.sql("SELECT start_date FROM trips WHERE id = ?").param(tripId)
                .query(LocalDate.class).single().plusDays(day - 1);
    }

    /** 그날의 order번째에 놓고 그날의 순서를 1부터 다시 매긴다. */
    private void move(int tripId, int id, Integer day, int order) {
        jdbc.sql("""
                WITH others AS (
                  SELECT id, row_number() OVER (ORDER BY position, id) AS n FROM trip_places
                  WHERE trip_id = :trip AND day IS NOT DISTINCT FROM :day::int AND id <> :id
                )
                UPDATE trip_places p SET position = CASE
                  WHEN p.id = :id THEN LEAST(:order, (SELECT count(*) + 1 FROM others))
                  ELSE (SELECT CASE WHEN n >= :order THEN n + 1 ELSE n END FROM others WHERE others.id = p.id) END
                WHERE p.trip_id = :trip AND p.day IS NOT DISTINCT FROM :day::int
                """).param("trip", tripId).param("day", day).param("id", id).param("order", order).update();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void remove(@PathVariable int tripId, @PathVariable int id) {
        int me = lock.requireMember(tripId);
        if (jdbc.sql("DELETE FROM trip_places WHERE id = ? AND trip_id = ?").params(id, tripId).update() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        events.edited(tripId, me);
        changes.record(tripId, me, TripChanges.Area.PLAN, TripChanges.Action.REMOVED);
    }

    private Integer day(int tripId, Object value) {
        if (value == null) {
            return null;
        }
        int days = jdbc.sql("SELECT days FROM trips WHERE id = ?").param(tripId).query(Integer.class).single();
        if (!(value instanceof Integer day) || day < 1 || day > days) {
            throw bad("며칠째인지는 1부터 여행 날 수까지다");
        }
        return day;
    }

    private static String time(Object value) {
        if (value != null && !(value instanceof String s && s.matches("([01]\\d|2[0-3]):[0-5]\\d"))) {
            throw bad("시간은 09:30 모양이다");
        }
        return (String) value;
    }

    /** 앞뒤 공백을 뺀 글. 보이는 글자가 없으면 null이고, 글자가 아니거나 제어 문자가 있거나 너무 길면 400이다. */
    private static String text(Object value, int max, String message) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof String input)) {
            throw bad(message);
        }
        String text = input.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        // \p{Cs}는 짝이 없는 이모지 반쪽이다. DB에 넣을 수 없다
        if (text.matches("(?s).*[\\p{Cc}\\p{Cs}].*") || text.length() > max) {
            throw bad(message);
        }
        return text.matches("[\\s\\p{Z}\\p{Cf}]*") ? null : text;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
