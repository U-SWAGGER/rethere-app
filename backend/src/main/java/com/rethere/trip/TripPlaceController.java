package com.rethere.trip;

import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 여행에 담고 뺀다. 참여한 일행이면 누구나 한다. 담은 것은 GET /api/trips/{번호}가 준다. */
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

    TripPlaceController(JdbcClient jdbc, TripLock lock, PlaceRepository places, TripPlaces tripPlaces) {
        this.jdbc = jdbc;
        this.lock = lock;
        this.places = places;
        this.tripPlaces = tripPlaces;
    }

    /**
     * 촬영지면 placeId를, 아니면 name과 kind를 보낸다. day(며칠째), time("09:30"), memo는 비울 수 있다.
     * 그날의 맨 뒤에 넣는다. 담을 수 없는 장소면 409다. 숨긴 장소인지 없는 번호인지는 알리지 않는다.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TripPlaces.Item add(@PathVariable int tripId, @RequestBody Map<String, Object> body) {
        lock.requireMember(tripId);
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
        if (placeId != null && places.findVisible((Integer) placeId)
                .filter(p -> p.isAddable() && p.getVisitState() != Place.VisitState.GONE).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "담을 수 없는 장소다");
        }
        int id = jdbc.sql("""
                INSERT INTO trip_places (trip_id, day, position, visit_time, place_id, name, kind, memo)
                SELECT :trip, :day::int, COALESCE(MAX(position), 0) + 1, :time::time, :place::int, :name, :kind, :memo
                FROM trip_places WHERE trip_id = :trip AND day IS NOT DISTINCT FROM :day::int
                RETURNING id
                """).param("trip", tripId).param("day", day).param("time", time).param("place", placeId)
                .param("name", name).param("kind", kind).param("memo", memo).query(Integer.class).single();
        return tripPlaces.of(tripId).stream().filter(i -> i.id() == id).findFirst().orElseThrow();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void remove(@PathVariable int tripId, @PathVariable int id) {
        lock.requireMember(tripId);
        if (jdbc.sql("DELETE FROM trip_places WHERE id = ? AND trip_id = ?").params(id, tripId).update() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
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
