package com.rethere.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.rethere.user.TestUsers;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 대상 번호는 지어낸 값이다. */
@SpringBootTest
@Testcontainers
@Transactional
class NotificationSenderTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    NotificationSender sender;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 모든_종류를_넣을_수_있다() {
        int user = TestUsers.member(jdbc);
        for (NotificationType type : NotificationType.values()) {
            sender.schedule(user, type, 1, Instant.now());
        }
        assertThat(count(user)).isEqualTo(NotificationType.values().length);
    }

    @Test
    void 바로_보낸_알림은_한_사람이_있고_아직_읽지_않았다() {
        int user = TestUsers.member(jdbc);
        int actor = TestUsers.member(jdbc);

        sender.send(user, NotificationType.TRIP_INVITE, 7, actor);

        assertThat(jdbc.queryForMap("""
                SELECT type, target_id, actor_id, read_at, send_at <= clock_timestamp() + interval '1 minute' AS due
                FROM notifications WHERE user_id = ?
                """, user))
                .containsEntry("type", "TRIP_INVITE").containsEntry("target_id", 7)
                .containsEntry("actor_id", actor).containsEntry("read_at", null).containsEntry("due", true);
    }

    @Test
    void 같은_예약_알림은_여러_번_넣어도_하나다() {
        int user = TestUsers.member(jdbc);
        Instant at = Instant.parse("2027-01-02T04:00:00Z");

        sender.schedule(user, NotificationType.REVIEW_REQUEST, 7, at);
        sender.schedule(user, NotificationType.REVIEW_REQUEST, 7, at);
        assertThat(count(user)).isEqualTo(1);

        sender.schedule(user, NotificationType.REVIEW_REQUEST, 7, at.plusSeconds(86400));
        assertThat(count(user)).isEqualTo(2);
    }

    @Test
    void 사용자를_지우면_받은_알림과_일으킨_알림이_지워진다() {
        int user = TestUsers.member(jdbc);
        int actor = TestUsers.member(jdbc);
        sender.send(user, NotificationType.FRIEND_REQUEST, actor, actor);
        sender.send(actor, NotificationType.TRIP_JOINED, 7, user);

        jdbc.update("DELETE FROM users WHERE id = ?", actor);
        assertThat(count(user)).isZero();
        assertThat(count(actor)).isZero();
    }

    private int count(int userId) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Integer.class, userId);
    }
}
