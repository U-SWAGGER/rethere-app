package com.rethere.notification;

import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 다른 기능이 알림을 넣을 때 쓴다. 부르는 쪽의 트랜잭션에 들어가므로, 그 일이 취소되면 알림도 가지 않는다.
 */
@Component
public class NotificationSender {

    private final JdbcClient jdbc;

    NotificationSender(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 사람이 한 일을 바로 알린다. actorId는 그 일을 한 사람이다. */
    public void send(int userId, NotificationType type, int targetId, int actorId) {
        insert(userId, type, targetId, actorId, Instant.now());
    }

    /** 서버가 정한 시각에 보이게 한다. 같은 것을 여러 번 넣어도 한 번만 간다. */
    public void schedule(int userId, NotificationType type, int targetId, Instant sendAt) {
        insert(userId, type, targetId, null, sendAt);
    }

    private void insert(int userId, NotificationType type, int targetId, Integer actorId, Instant sendAt) {
        jdbc.sql("""
                INSERT INTO notifications (user_id, type, target_id, actor_id, send_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (user_id, type, target_id, actor_id, send_at) DO NOTHING
                """)
                .params(userId, type.name(), targetId, actorId, sendAt.atOffset(ZoneOffset.UTC))
                .update();
    }
}
