package com.rethere.trash;

import com.rethere.review.application.usecase.ReviewCommandUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 지운 지 30일이 지난 것, 로그인만 하고 24시간 동안 가입하지 않은 사람, 90일이 지난 방문 수와 채널별 가입 수,
 * 1년이 지난 관리자의 접속 기록을 완전히 지운다. 지울 때는 deleted_at만 채우고, 줄을 없애는 일은 여기 한 곳에서 한다.
 */
@Component
public class TrashCleaner {

    /** 지운 뒤 되살릴 수 있는 날 수. */
    public static final int KEEP_DAYS = 30;
    /** 처음 로그인하고 가입을 기다리는 시간. 카카오 운영정책에서 정한 만큼이다. */
    private static final int JOIN_HOURS = 24;
    /** 화면의 방문 수를 두는 날 수 [결정, 병찬, 2026-12-29]. 채널별 가입 수도 그 주의 월요일부터 같은 만큼 둔다 [제안]. */
    private static final int VISIT_DAYS = 90;

    private static final Logger log = LoggerFactory.getLogger(TrashCleaner.class);

    private final JdbcClient jdbc;
    private final ReviewCommandUseCase reviews;

    TrashCleaner(JdbcClient jdbc, ReviewCommandUseCase reviews) {
        this.jdbc = jdbc;
        this.reviews = reviews;
    }

    // 정해진 시각에 한 번만 돌면 그때 서버가 꺼져 있을 때 하루가 밀린다
    @Scheduled(initialDelay = 10, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public void clean() {
        // 일행은 여행과 함께 지워진다 (ON DELETE CASCADE)
        int trips = jdbc.sql("DELETE FROM trips WHERE deleted_at <= now() - make_interval(days => ?)")
                .param(KEEP_DAYS).update();
        if (trips > 0) {
            log.info("지운 지 {}일이 지난 여행 {}개를 완전히 지웠다", KEEP_DAYS, trips);
        }
        int purged = reviews.purge(KEEP_DAYS);
        if (purged > 0) {
            log.info("지운 지 {}일이 지난 리뷰 {}개를 완전히 지웠다", KEEP_DAYS, purged);
        }
        cleanNotJoined();
        int visits = cleanCounts("screen_visits", "day") + cleanCounts("guest_visits", "day")
                + cleanCounts("signup_counts", "week");
        if (visits > 0) {
            log.info("{}일이 지난 방문 수와 가입 수 {}줄을 지웠다", VISIT_DAYS, visits);
        }
        // 기간을 늘리면 표의 트리거(V48)도 새 V 파일로 함께 늘린다
        int accesses = jdbc.sql("DELETE FROM admin_access_logs WHERE accessed_at <= now() - interval '1 year'").update();
        if (accesses > 0) {
            log.info("1년이 지난 관리자의 접속 기록 {}줄을 지웠다", accesses);
        }
    }

    private int cleanCounts(String table, String date) {
        return jdbc.sql("DELETE FROM " + table + " WHERE " + date + " <= (now() AT TIME ZONE 'Asia/Seoul')::date - ?")
                .param(VISIT_DAYS).update();
    }

    /** 동의를 받기 전에 저장한 회원 번호를 오래 두지 않는다 [결정, 2026-12-29]. 다시 로그인하면 새로 만든다. */
    private void cleanNotJoined() {
        // 먼저 잠근다. 그사이 가입을 끝냈으면 여기서 빠지고, 뒤에 가입하려고 하면 없는 사용자가 된다
        Integer[] ids = jdbc.sql("""
                SELECT id FROM users WHERE joined_at IS NULL AND created_at <= now() - make_interval(hours => ?)
                ORDER BY id FOR UPDATE
                """).param(JOIN_HOURS).query(Integer.class).list().toArray(Integer[]::new);
        if (ids.length == 0) {
            return;
        }
        jdbc.sql("DELETE FROM user_logins WHERE user_id = ANY (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM users WHERE id = ANY (:ids)").param("ids", ids).update();
        log.info("{}시간 동안 가입하지 않은 {}명을 지웠다", JOIN_HOURS, ids.length);
    }
}
