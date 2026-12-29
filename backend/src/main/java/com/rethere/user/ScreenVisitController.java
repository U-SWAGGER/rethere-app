package com.rethere.user;

import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 이용 기록 분석(#199). 동의한 사람이 연 화면의 수만 세고, 누가 봤는지는 남기지 않는다. 90일 뒤에 TrashCleaner가 지운다. */
@RestController
class ScreenVisitController {

    private static final String TODAY = "(now() AT TIME ZONE 'Asia/Seoul')::date";

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    ScreenVisitController(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    record Visit(Screen screen) {
    }

    /** 최근 7일, 30일, 90일의 수다. 오늘도 들어간다. */
    record Count(Screen screen, long days7, long days30, long days90) {
    }

    /** agreed는 지금 동의한 사람 수다. screens에는 아무도 보지 않은 화면도 0으로 들어 있다. */
    record Visits(int agreed, List<Count> screens) {
    }

    /** 화면을 열 때마다 부른다. 동의하지 않았으면 세지 않고, 똑같이 204를 준다. */
    @PostMapping("/api/visits")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void visit(@RequestBody Visit visit) {
        if (visit.screen() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "화면의 종류를 보낸다");
        }
        // 화면이 아니라 여기서 동의를 확인한다. 다른 기기에서 껐어도 세지 않는다
        jdbc.sql("INSERT INTO screen_visits AS v (day, screen, visits) SELECT " + TODAY + """
                , :screen, 1 WHERE EXISTS (SELECT 1 FROM user_consents WHERE user_id = :me AND item = 'USAGE')
                ON CONFLICT (day, screen) DO UPDATE SET visits = v.visits + 1
                """).param("screen", visit.screen().name()).param("me", currentUser.get().getId()).update();
    }

    /** 많이 본 화면부터 준다. 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다. */
    @GetMapping("/api/admin/visits")
    Visits list() {
        int agreed = jdbc.sql("SELECT count(*) FROM user_consents WHERE item = 'USAGE'").query(Integer.class).single();
        String[] screens = Arrays.stream(Screen.values()).map(Screen::name).toArray(String[]::new);
        return new Visits(agreed, jdbc.sql("""
                SELECT s.screen, COALESCE(sum(v.visits) FILTER (WHERE v.day > %1$s - 7), 0) AS days7,
                    COALESCE(sum(v.visits) FILTER (WHERE v.day > %1$s - 30), 0) AS days30,
                    COALESCE(sum(v.visits), 0) AS days90
                FROM unnest(:screens) WITH ORDINALITY AS s (screen, seq)
                LEFT JOIN screen_visits v ON v.screen = s.screen AND v.day > %1$s - 90
                GROUP BY s.screen, s.seq ORDER BY days30 DESC, days90 DESC, s.seq
                """.formatted(TODAY)).param("screens", screens).query(Count.class).list());
    }
}
