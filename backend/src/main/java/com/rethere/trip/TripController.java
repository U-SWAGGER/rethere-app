package com.rethere.trip;

import com.rethere.user.CurrentUser;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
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
            SELECT t.id, t.title, t.start_date, t.start_date + t.days - 1 AS end_date
            FROM trips t
            """;

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final TripAccess access;

    TripController(JdbcClient jdbc, CurrentUser currentUser, TripAccess access) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.access = access;
    }

    /** 날짜는 "2027-01-14" 모양이다. 하루 여행이면 두 날짜가 같다. */
    record Trip(Integer id, String title, LocalDate startDate, LocalDate endDate) {
    }

    /** endDate를 비우면 하루 여행이다. */
    record NewTrip(String title, LocalDate startDate, LocalDate endDate) {
    }

    /** 내가 참여한 여행. 늦게 떠나는 것부터 준다. */
    @GetMapping
    List<Trip> list() {
        return jdbc.sql(SELECT + """
                JOIN trip_members m ON m.trip_id = t.id
                WHERE m.user_id = ? AND m.status = 'JOINED' AND t.deleted_at IS NULL
                ORDER BY t.start_date DESC, t.id DESC
                """).param(currentUser.get().getId()).query(Trip.class).list();
    }

    @GetMapping("/{id}")
    Trip get(@PathVariable int id) {
        access.requireMember(id);
        return find(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Trip create(@RequestBody NewTrip request) {
        String title = cleanTitle(request.title());
        int days = countDays(request.startDate(), request.endDate());
        // 여행과 만든 사람을 한 번에 넣는다. 하나만 남는 일이 없다
        int id = jdbc.sql("""
                WITH created AS (INSERT INTO trips (title, start_date, days) VALUES (?, ?, ?) RETURNING id)
                INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)
                SELECT id, ?, 'OWNER', 'JOINED', now(), gen_random_uuid() FROM created RETURNING trip_id
                """).params(title, request.startDate(), days, currentUser.get().getId())
                .query(Integer.class).single();
        return find(id);
    }

    private Trip find(int id) {
        return jdbc.sql(SELECT + "WHERE t.id = ?").param(id).query(Trip.class).single();
    }

    /** 앞뒤 공백을 뺀 이름. 보이는 글자가 없거나, 제어 문자가 있거나, 20자를 넘으면 400이다. */
    private static String cleanTitle(String input) {
        String title = input == null ? "" : input.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        if (title.matches("[\\s\\p{Z}\\p{Cf}]*") || title.matches("(?s).*\\p{Cc}.*") || title.length() > TITLE_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "여행 이름은 1자부터 20자까지다");
        }
        return title;
    }

    private static int countDays(LocalDate start, LocalDate end) {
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
