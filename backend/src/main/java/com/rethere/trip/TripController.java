package com.rethere.trip;

import com.rethere.trash.TrashCleaner;
import com.rethere.user.CurrentUser;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/trips")
class TripController {

    static final int TITLE_MAX = 20;
    static final int DAYS_MAX = 31;

    private static final String SELECT = """
            SELECT t.id, t.title, t.start_date, t.start_date + t.days - 1 AS end_date, m.role = 'OWNER' AS owner,
                   (SELECT count(*) FROM trip_places p WHERE p.trip_id = t.id AND p.place_id IS NOT NULL) AS place_count
            FROM trips t JOIN trip_members m ON m.trip_id = t.id
            WHERE m.user_id = :me AND m.status = 'JOINED'
            """;

    // 지웠지만 아직 되살릴 수 있는 여행
    private static final String RESTORABLE = " t.deleted_at > now() - make_interval(days => :keep) ";

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final TripAccess access;
    private final TripLock lock;
    private final TripPlaces places;
    private final TripCreator creator;
    private final TripEvents events;
    private final TripChanges changes;

    TripController(JdbcClient jdbc, CurrentUser currentUser, TripAccess access, TripLock lock, TripPlaces places,
            TripCreator creator, TripEvents events, TripChanges changes) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.access = access;
        this.lock = lock;
        this.places = places;
        this.creator = creator;
        this.events = events;
        this.changes = changes;
    }

    /** 날짜는 "2027-01-14" 모양이다. 하루 여행이면 두 날짜가 같다. owner는 내가 만든 사람인지, placeCount는 담은 촬영지의 수다. */
    record Trip(Integer id, String title, LocalDate startDate, LocalDate endDate, boolean owner, int placeCount) {
    }

    /** 일정을 마지막으로 고친 때와 사람. 탈퇴했으면 name이 null이다. me는 내가 고쳤는지다. */
    record Edit(OffsetDateTime at, String name, boolean me) {
    }

    /** 여행 하나와 담은 것. 만든 뒤에 아무도 고치지 않았으면 edited가 null이다. logKey는 내 여행 기록의 키라서 나에게만 준다. */
    record TripDetail(Integer id, String title, LocalDate startDate, LocalDate endDate, boolean owner,
            int placeCount, Edit edited, UUID logKey, List<TripPlaces.Item> places) {
    }

    /** 만들 때와 고칠 때 모두 이 값을 전부 보낸다. endDate를 비우면 하루 여행이다. */
    record TripInput(String title, LocalDate startDate, LocalDate endDate) {
    }

    /** 내가 참여한 여행. 늦게 떠나는 것부터 준다. */
    @GetMapping
    List<Trip> list() {
        return jdbc.sql(SELECT + """
                AND t.deleted_at IS NULL
                ORDER BY t.start_date DESC, t.id DESC
                """).param("me", currentUser.get().getId()).query(Trip.class).list();
    }

    /** 내가 만들고 지운 여행. 되살릴 수 있는 것만, 나중에 지운 것부터 준다. */
    @GetMapping("/deleted")
    List<Trip> deleted() {
        return jdbc.sql(SELECT + "AND m.role = 'OWNER' AND" + RESTORABLE + "ORDER BY t.deleted_at DESC, t.id DESC")
                .param("me", currentUser.get().getId()).param("keep", TrashCleaner.KEEP_DAYS)
                .query(Trip.class).list();
    }

    @GetMapping("/{id}")
    TripDetail get(@PathVariable int id) {
        int me = access.requireMember(id);
        Trip t = find(id);
        Edit edited = jdbc.sql("""
                SELECT t.updated_at AS at, u.nickname AS name, m.id = ? AS me
                FROM trips t JOIN trip_members m ON m.id = t.updated_by LEFT JOIN users u ON u.id = m.user_id
                WHERE t.id = ?
                """).params(me, id).query(Edit.class).optional().orElse(null);
        return new TripDetail(t.id(), t.title(), t.startDate(), t.endDate(), t.owner(), t.placeCount(), edited,
                jdbc.sql("SELECT record_key FROM trip_members WHERE id = ?").param(me).query(UUID.class).single(),
                places.of(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Trip create(@RequestBody TripInput request) {
        String title = cleanTitle(request.title());
        int days = countDays(request.startDate(), request.endDate());
        return find(creator.create(title, request.startDate(), days, null));
    }

    /** 일행도 고칠 수 있다. 여행이 짧아지면 남는 날에 담은 것은 지우지 않고 "날짜를 안 정한 것"으로 옮긴다. */
    @PatchMapping("/{id}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Trip update(@PathVariable int id, @RequestBody TripInput request) {
        int me = lock.requireMember(id);
        String title = cleanTitle(request.title());
        int days = countDays(request.startDate(), request.endDate());
        // 가는 날이 바뀌면 요일이 달라져 경고를 다시 확인해야 한다
        jdbc.sql("""
                UPDATE trip_places SET warning_checked = false WHERE trip_id = ? AND day IS NOT NULL
                AND (SELECT start_date FROM trips WHERE id = trip_id) <> ?
                """).params(id, request.startDate()).update();
        jdbc.sql("UPDATE trips SET title = ?, start_date = ?, days = ? WHERE id = ?")
                .params(title, request.startDate(), days, id).update();
        jdbc.sql("""
                UPDATE trip_places p SET day = NULL, position = r.position
                FROM (SELECT id, row_number() OVER (ORDER BY day NULLS FIRST, position, id) AS position
                      FROM trip_places WHERE trip_id = ? AND (day IS NULL OR day > ?)) r
                WHERE p.id = r.id
                """).params(id, days).update();
        events.edited(id, me);
        changes.record(id, me, TripChanges.Area.PLAN, TripChanges.Action.EDITED);
        return find(id);
    }

    /** 숨기기만 한다. 30일 뒤 TrashCleaner가 완전히 지운다. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable int id) {
        access.requireOwner(id);
        jdbc.sql("UPDATE trips SET deleted_at = now() WHERE id = ? AND deleted_at IS NULL").param(id).update();
        events.changed(id);
    }

    /**
     * 만든 사람만 되살린다. 지운 여행은 TripAccess가 늘 막으므로 여기서만 따로 확인한다.
     * 지우지 않았거나, 30일이 지났거나, 만든 사람이 아니면 모두 404다.
     */
    @PostMapping("/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void restore(@PathVariable int id) {
        int restored = jdbc.sql("UPDATE trips t SET deleted_at = NULL WHERE t.id = :id AND" + RESTORABLE + """
                AND EXISTS (SELECT 1 FROM trip_members m
                            WHERE m.trip_id = t.id AND m.user_id = :me AND m.role = 'OWNER')
                """).param("id", id).param("keep", TrashCleaner.KEEP_DAYS)
                .param("me", currentUser.get().getId()).update();
        if (restored == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private Trip find(int id) {
        return jdbc.sql(SELECT + "AND t.id = :id").param("me", currentUser.get().getId()).param("id", id)
                .query(Trip.class).single();
    }

    /** 앞뒤 공백을 뺀 이름. 보이는 글자가 없거나, 제어 문자가 있거나, 20자를 넘으면 400이다. */
    private static String cleanTitle(String input) {
        String title = input == null ? "" : input.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        if (title.matches("[\\s\\p{Z}\\p{Cf}]*") || title.matches("(?s).*\\p{Cc}.*") || title.length() > TITLE_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "여행 이름은 1자부터 20자까지다");
        }
        return title;
    }

    static int countDays(LocalDate start, LocalDate end) {
        // 해를 잘못 적은 것을 막는다. DB가 담지 못하는 날짜도 여기서 걸린다
        if (start == null || start.getYear() < 1900 || start.getYear() > 2100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "가는 날이 없거나 쓸 수 없는 날짜다");
        }
        long days = end == null ? 1 : ChronoUnit.DAYS.between(start, end) + 1;
        if (days < 1 || days > DAYS_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "오는 날이 가는 날보다 빠르거나 31일을 넘는다");
        }
        return (int) days;
    }
}
