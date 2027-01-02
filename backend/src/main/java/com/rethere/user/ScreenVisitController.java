package com.rethere.user;

import java.security.Principal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 화면을 연 수. 회원은 이용 기록 분석에 동의한 사람의 것만 세고(#199), 로그인하지 않은 사람의 것은 다른 표에 센다(#266).
 * 누가 봤는지는 남기지 않는다. 숫자를 부풀리는 요청을 막으려고 IP를 모으지도 않는다 [결정, 2027-01-02].
 * 90일 뒤에 TrashCleaner가 지운다.
 */
@RestController
class ScreenVisitController {

    private static final String TODAY = "(now() AT TIME ZONE 'Asia/Seoul')::date";

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    ScreenVisitController(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /** channel은 꼬리표가 붙은 링크로 들어온 첫 화면에만 있다. 회원의 것은 세지 않는다. */
    record Visit(Screen screen, Channel channel) {
    }

    /** 최근 7일, 30일, 90일의 수다. 오늘도 들어간다. */
    record Count(Screen screen, long days7, long days30, long days90) {
    }

    /** 들어온 채널마다의 수. 꼬리표가 없는 것(NONE)도 있다. */
    record ChannelCount(String channel, long days7, long days30, long days90) {
    }

    /** week는 그 주의 월요일이다. */
    record SignupCount(LocalDate week, String channel, int signups) {
    }

    /**
     * agreed는 지금 동의한 사람 수다. screens는 회원, guests와 channels는 로그인하지 않은 사람의 것이고,
     * 아무도 보지 않은 화면과 채널도 0으로 들어 있다.
     */
    record Visits(int agreed, List<Count> screens, List<Count> guests, List<ChannelCount> channels,
            List<SignupCount> signups) {
    }

    /** 화면을 열 때마다 누구나 부른다. 회원이 동의하지 않았으면 세지 않고, 똑같이 204를 준다. */
    @PostMapping("/api/visits")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void visit(@RequestBody Visit visit, Principal login) {
        if (visit.screen() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "화면의 종류를 보낸다");
        }
        if (login == null) {
            jdbc.sql("INSERT INTO guest_visits AS v (day, screen, channel, visits) VALUES (" + TODAY + """
                    , :screen, :channel, 1) ON CONFLICT (day, screen, channel) DO UPDATE SET visits = v.visits + 1
                    """).param("screen", visit.screen().name())
                    .param("channel", visit.channel() == null ? Channel.NONE : visit.channel().name()).update();
            return;
        }
        // 정지됐거나 탈퇴한 사람의 세션이면 비어 있다. 로그인하지 않은 사람으로 바꿔 세지 않는다
        currentUser.find().ifPresent(me -> countMember(visit.screen(), me.getId()));
    }

    private void countMember(Screen screen, Integer me) {
        // 화면이 아니라 여기서 동의를 확인한다. 다른 기기에서 껐어도 세지 않는다
        jdbc.sql("INSERT INTO screen_visits AS v (day, screen, visits) SELECT " + TODAY + """
                , :screen, 1 WHERE EXISTS (SELECT 1 FROM user_consents WHERE user_id = :me AND item = 'USAGE')
                ON CONFLICT (day, screen) DO UPDATE SET visits = v.visits + 1
                """).param("screen", screen.name()).param("me", me).update();
    }

    /** 많이 본 것부터 준다. 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다. */
    @GetMapping("/api/admin/visits")
    Visits list() {
        int agreed = jdbc.sql("SELECT count(*) FROM user_consents WHERE item = 'USAGE'").query(Integer.class).single();
        List<String> screens = Arrays.stream(Screen.values()).map(Screen::name).toList();
        List<String> channels = Stream.concat(Arrays.stream(Channel.values()).map(Channel::name),
                Stream.of(Channel.NONE)).toList();
        return new Visits(agreed, counts("screen_visits", "screen", screens, Count.class),
                counts("guest_visits", "screen", screens, Count.class),
                counts("guest_visits", "channel", channels, ChannelCount.class), signups());
    }

    /** 표와 칸의 이름은 위에서 적은 것만 들어온다. */
    private <T> List<T> counts(String table, String column, List<String> names, Class<T> type) {
        return jdbc.sql("""
                SELECT s.%2$s, COALESCE(sum(v.visits) FILTER (WHERE v.day > %3$s - 7), 0) AS days7,
                    COALESCE(sum(v.visits) FILTER (WHERE v.day > %3$s - 30), 0) AS days30,
                    COALESCE(sum(v.visits), 0) AS days90
                FROM unnest(:names) WITH ORDINALITY AS s (%2$s, seq)
                LEFT JOIN %1$s v ON v.%2$s = s.%2$s AND v.day > %3$s - 90
                GROUP BY s.%2$s, s.seq ORDER BY days30 DESC, days90 DESC, s.seq
                """.formatted(table, column, TODAY)).param("names", names.toArray(String[]::new)).query(type).list();
    }

    /** 끝난 주만 준다. 이번 주의 수를 날마다 보면 그날 가입한 사람이 어디서 왔는지 짐작할 수 있다. */
    private List<SignupCount> signups() {
        return jdbc.sql("SELECT week, channel, signups FROM signup_counts WHERE week <= " + TODAY + " - 7"
                + " ORDER BY week DESC, signups DESC, channel").query(SignupCount.class).list();
    }
}
