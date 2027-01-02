package com.rethere.trash;

import static org.assertj.core.api.Assertions.assertThat;

import com.rethere.CopiedDb;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
@Transactional
class TrashCleanerTest {

    @Container
    @ServiceConnection
    static final CopiedDb DB = new CopiedDb();

    @Autowired
    TrashCleaner cleaner;

    @Autowired
    ScheduledTaskHolder scheduled;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transaction;

    @Test
    void 지운_지_30일이_지난_여행만_일행과_함께_없앤다() {
        int kept = trip("NULL");
        int recent = trip("now() - interval '29 days 23 hours'");
        int old = trip("now() - interval '30 days'");

        cleaner.clean();

        assertThat(jdbc.queryForList("SELECT id FROM trips", Integer.class))
                .containsExactlyInAnyOrder(kept, recent).doesNotContain(old);
        assertThat(jdbc.queryForList("SELECT trip_id FROM trip_members", Integer.class))
                .containsExactlyInAnyOrder(kept, recent);
    }

    @Test
    void 일_년이_지난_관리자의_접속_기록만_지운다() {
        jdbc.update("""
                INSERT INTO admin_access_logs (admin_id, accessed_at, ip, action)
                VALUES (1, now() - interval '1 year', '203.0.113.7', '지난 것'),
                       (1, now() - interval '1 year' + interval '1 minute', '203.0.113.7', '남는 것')
                """);

        cleaner.clean();

        assertThat(jdbc.queryForList("SELECT action FROM admin_access_logs", String.class)).containsExactly("남는 것");
    }

    @Test
    void 지출과_메모가_있는_여행도_모두_함께_없앤다() {
        int old = trip("now() - interval '30 days'");
        int member = jdbc.queryForObject("SELECT id FROM trip_members WHERE trip_id = ?", Integer.class, old);
        jdbc.update("INSERT INTO expenses (trip_id, name, amount, payer_id, created_by) VALUES (?, '지어낸 지출', 1000, ?, ?)",
                old, member, member);
        jdbc.update("INSERT INTO trip_memos (trip_id, content, created_by, updated_by) VALUES (?, '지어낸 메모', ?, ?)",
                old, member, member);

        cleaner.clean();

        assertThat(jdbc.queryForObject("SELECT (SELECT count(*) FROM trips) + (SELECT count(*) FROM trip_members)"
                + " + (SELECT count(*) FROM expenses) + (SELECT count(*) FROM trip_memos)", Integer.class)).isZero();
    }

    @Test
    void 지운_지_30일이_지난_리뷰만_없애고_확인_기록은_날짜와_응답만_남긴다() {
        int kept = review("NULL");
        int recent = review("now() - interval '29 days 23 hours'");
        review("now() - interval '30 days'");

        cleaner.clean();

        assertThat(jdbc.queryForList("SELECT id FROM reviews", Integer.class)).containsExactlyInAnyOrder(kept, recent);
        assertThat(jdbc.queryForList("SELECT note FROM status_checks WHERE review_id IS NOT NULL", String.class))
                .containsExactly("지어낸 한 줄", "지어낸 한 줄");
        assertThat(jdbc.queryForMap("SELECT answer, note FROM status_checks WHERE review_id IS NULL"))
                .containsEntry("answer", "OTHER").containsEntry("note", null);
    }

    @Test
    void 로그인만_하고_24시간_동안_가입하지_않은_사람만_지운다() {
        int recent = firstLogin(TestUsers.notJoined(jdbc), "23 hours 59 minutes");
        int old = firstLogin(TestUsers.notJoined(jdbc), "24 hours");
        int member = firstLogin(TestUsers.member(jdbc), "90 days");

        cleaner.clean();

        assertThat(jdbc.queryForList("SELECT id FROM users", Integer.class)).contains(recent, member).doesNotContain(old);
        assertThat(jdbc.queryForList("SELECT user_id FROM user_logins", Integer.class))
                .containsExactlyInAnyOrder(recent, member);
    }

    @Test
    void 센_지_90일이_지난_방문_수만_지운다() {
        jdbc.update("INSERT INTO screen_visits SELECT (now() AT TIME ZONE 'Asia/Seoul')::date - ago, 'HOME', 1"
                + " FROM unnest(ARRAY[0, 89, 90, 200]) ago");

        cleaner.clean();

        assertThat(jdbc.queryForList("SELECT (now() AT TIME ZONE 'Asia/Seoul')::date - day FROM screen_visits ORDER BY 1",
                Integer.class)).containsExactly(0, 89);
    }

    @Test
    void 로그인하지_않은_방문_수와_채널별_가입_수도_90일이_지나면_지운다() {
        jdbc.update("INSERT INTO guest_visits SELECT (now() AT TIME ZONE 'Asia/Seoul')::date - ago, 'HOME', 'NONE', 1"
                + " FROM unnest(ARRAY[0, 89, 90, 200]) ago");
        // 월요일만 넣을 수 있다. 12주 전의 월요일은 84~90일 전, 11주 전은 77~83일 전, 13주 전은 91~97일 전이다
        jdbc.update("INSERT INTO signup_counts SELECT date_trunc('week', now() AT TIME ZONE 'Asia/Seoul')::date - 7 * ago,"
                + " 'THREADS', ago + 1 FROM unnest(ARRAY[0, 11, 13]) ago");

        cleaner.clean();

        assertThat(jdbc.queryForList("SELECT (now() AT TIME ZONE 'Asia/Seoul')::date - day FROM guest_visits ORDER BY 1",
                Integer.class)).containsExactly(0, 89);
        assertThat(jdbc.queryForList("SELECT signups - 1 FROM signup_counts ORDER BY 1", Integer.class))
                .containsExactly(0, 11);
    }

    private int firstLogin(int user, String ago) {
        jdbc.update("UPDATE users SET created_at = now() - ?::interval WHERE id = ?", ago, user);
        jdbc.update("INSERT INTO user_logins (provider, provider_user_id, user_id) VALUES ('KAKAO', ?, ?)",
                "지어낸 " + user, user);
        return user;
    }

    /** 탈퇴는 리뷰를 먼저 잠근다. 여기서 확인 기록을 먼저 잠그면 서로 기다리다 한쪽이 취소된다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 다른_곳에서_리뷰를_잠갔으면_확인_기록을_잠그지_않고_기다린다() throws Exception {
        int review = review("now() - interval '30 days'");
        try {
            CompletableFuture<Void> cleaning = transaction.execute(status -> {
                jdbc.queryForList("SELECT id FROM reviews WHERE id = ? FOR UPDATE", review);
                var running = CompletableFuture.runAsync(cleaner::clean);
                waitForLock();
                assertThat(jdbc.queryForList("SELECT id FROM status_checks WHERE review_id = ? FOR UPDATE NOWAIT", review))
                        .hasSize(1);
                return running;
            });
            cleaning.get(10, TimeUnit.SECONDS);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM reviews", Integer.class)).isZero();
        } finally {
            jdbc.update("DELETE FROM status_checks");
            jdbc.update("DELETE FROM reviews");
        }
    }

    @Test
    void 서버가_켜져_있으면_저절로_돈다() {
        assertThat(scheduled.getScheduledTasks()).anyMatch(task -> task.toString().contains("TrashCleaner.clean"));
    }

    private void waitForLock() {
        for (int i = 0; i < 100; i++) {
            if (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) > 0) {
                return;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new AssertionError("기다리는 잠금이 없다");
    }

    private int review(String deletedAt) {
        int place = TestPlaces.place(jdbc, "보임");
        int id = jdbc.queryForObject("INSERT INTO reviews (user_id, place_id, visited_on, rating, no_work, deleted_at)"
                + " VALUES (?, ?, '2026-05-01', 4, true, " + deletedAt + ") RETURNING id", Integer.class,
                TestUsers.member(jdbc), place);
        jdbc.update("INSERT INTO status_checks (place_id, checked_on, answer, note, source, review_id)"
                + " VALUES (?, '2026-05-01', 'OTHER', '지어낸 한 줄', 'REVIEW', ?)", place, id);
        return id;
    }

    private int trip(String deletedAt) {
        int id = jdbc.queryForObject("INSERT INTO trips (title, start_date, days, deleted_at)"
                + " VALUES ('지어낸 여행', '2027-01-14', 1, " + deletedAt + ") RETURNING id", Integer.class);
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, 'OWNER', 'JOINED', now(), gen_random_uuid())", id, TestUsers.member(jdbc));
        return id;
    }
}
