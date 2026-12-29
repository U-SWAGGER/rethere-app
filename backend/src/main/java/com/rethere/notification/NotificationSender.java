package com.rethere.notification;

import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 다른 기능이 알림을 넣을 때 쓴다. 부르는 쪽의 트랜잭션에 들어가므로, 그 일이 취소되면 알림도 가지 않는다.
 * 받는 사람이 끈 알림은 넣지 않는다.
 */
@Component
public class NotificationSender {

    /** 새 소식을 받는 사람. 동의한 지 2년이 지나면 다시 동의할 때까지 보내지 않는다 (정보통신망법 제50조 8항) */
    static final String READS_NEWS = "news_agreed_at > CAST(:now AS TIMESTAMPTZ) - INTERVAL '2 years'";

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

    /** 새 소식을 받겠다고 한 사람 모두에게 바로 보낸다. 보낸 사람 수를 돌려준다. */
    int sendNews(int newsId, Instant now) {
        return jdbc.sql("""
                INSERT INTO notifications (user_id, type, target_id, send_at)
                SELECT user_id, 'NEWS', :news, CAST(:now AS TIMESTAMPTZ) FROM notification_settings
                WHERE
                """ + READS_NEWS)
                .param("news", newsId).param("now", now.atOffset(ZoneOffset.UTC)).update();
    }

    int countNewsReaders(Instant now) {
        return jdbc.sql("SELECT count(*) FROM notification_settings WHERE " + READS_NEWS)
                .param("now", now.atOffset(ZoneOffset.UTC)).query(Integer.class).single();
    }

    private void insert(int userId, NotificationType type, int targetId, Integer actorId, Instant sendAt) {
        jdbc.sql("""
                INSERT INTO notifications (user_id, type, target_id, actor_id, send_at)
                SELECT :user, :type, :target, CAST(:actor AS INTEGER), CAST(:sendAt AS TIMESTAMPTZ)
                WHERE NOT EXISTS (SELECT 1 FROM notification_settings WHERE user_id = :user
                    AND (:type = 'REVIEW_REQUEST' AND NOT review_request OR :type = 'TRIP_EDITED' AND NOT trip_edited))
                ON CONFLICT (user_id, type, target_id, actor_id, send_at) DO NOTHING
                """)
                .param("user", userId).param("type", type.name()).param("target", targetId).param("actor", actorId)
                .param("sendAt", sendAt.atOffset(ZoneOffset.UTC))
                .update();
    }
}
