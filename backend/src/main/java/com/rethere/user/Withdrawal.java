package com.rethere.user;

import com.rethere.notification.NotificationSender;
import com.rethere.notification.NotificationType;
import com.rethere.photo.PhotoStorage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 탈퇴. 되돌릴 수 없다. 사용자의 줄을 지우고, 함께 쓰던 여행에는 이름 없는 일행의 줄만 남긴다 (docs/02).
 *
 * <p>친구와 알림, 리뷰, 목록은 외래 키가 함께 지운다. 사용자를 가리키는 표를 새로 만들면 여기서 지우거나 ON DELETE CASCADE를 건다.
 * 둘 다 빠뜨리면 DB가 막아서 탈퇴가 실패한다. 리뷰 사진은 파일도 지워야 해서 여기서 지운다.
 */
@Component
class Withdrawal {

    private static final String MY_TRIPS = "SELECT trip_id FROM trip_members WHERE user_id = ?";

    private final JdbcClient jdbc;
    private final NotificationSender notifications;
    private final PhotoStorage photos;

    Withdrawal(JdbcClient jdbc, NotificationSender notifications, PhotoStorage photos) {
        this.jdbc = jdbc;
        this.photos = photos;
        this.notifications = notifications;
    }

    /** 탈퇴할 사람의 여행과 사용자를 잠근다. 그사이 여행이 늘거나 줄었으면 409다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void lock(int userId) {
        // 여행을 번호 순서로, 그다음 사용자를 잠근다. 지출이나 다른 사람의 탈퇴와 순서가 다르면 서로 기다리다 멈춘다 (docs/18)
        List<Integer> locked = jdbc.sql("SELECT id FROM trips WHERE id IN (" + MY_TRIPS
                + ") ORDER BY id FOR NO KEY UPDATE").param(userId).query(Integer.class).list();
        jdbc.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(userId).query(Integer.class).optional();
        // 사용자를 잠근 뒤에는 새 여행에 들어갈 수 없다. 그전에 들어간 여행은 잠그지 못했으므로 처음부터 다시 한다
        if (!locked.equals(jdbc.sql(MY_TRIPS + " ORDER BY trip_id").param(userId).query(Integer.class).list())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "그사이 여행이 바뀌었다");
        }
    }

    /** 그사이 여행이 늘거나 줄었으면 409다. 아무것도 바뀌지 않았으니 다시 부르면 된다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void withdraw(int userId) {
        lock(userId);
        jdbc.sql("""
                DELETE FROM trips t USING trip_members me
                WHERE me.trip_id = t.id AND me.user_id = ? AND me.role = 'OWNER' AND NOT EXISTS (
                    SELECT 1 FROM trip_members m WHERE m.trip_id = t.id AND m.id <> me.id AND m.status = 'JOINED')
                """).param(userId).update();
        List<Integer> handOver = jdbc.sql(MY_TRIPS + " AND role = 'OWNER'").param(userId)
                .query(Integer.class).list();
        // 지출이 있으면 정산에서는 계속 나눈다. 하나도 없으면 나가기와 똑같이 뺀다. 초대만 받은 사람은 나눈 적이 없으므로 넣지 않는다
        jdbc.sql("""
                UPDATE trip_members SET user_id = NULL, record_key = NULL, role = 'MEMBER', status = 'LEFT', reinvited_until = NULL,
                    in_settlement = in_settlement AND status <> 'INVITED'
                        AND EXISTS (SELECT 1 FROM expenses e WHERE e.trip_id = trip_members.trip_id)
                WHERE user_id = ?
                """).param(userId).update();
        for (int tripId : handOver) {
            int heir = jdbc.sql("""
                    UPDATE trip_members SET role = 'OWNER' WHERE id = (
                        SELECT id FROM trip_members WHERE trip_id = ? AND status = 'JOINED'
                        ORDER BY joined_at, id LIMIT 1) RETURNING user_id
                    """).param(tripId).query(Integer.class).single();
            // 일으킨 사람을 적으면 아래에서 사용자를 지울 때 알림도 함께 지워진다
            notifications.schedule(heir, NotificationType.TRIP_HANDED_OVER, tripId, Instant.now());
        }

        // 리뷰를 잠그면 그사이 사진을 더 올릴 수 없다. 남은 사진 파일이 없게 한다
        jdbc.sql("SELECT id FROM reviews WHERE user_id = ? ORDER BY id FOR UPDATE").param(userId).query(Integer.class)
                .list();
        photos.deleteAfterCommit(jdbc.sql("""
                DELETE FROM review_photos WHERE review_id IN (SELECT id FROM reviews WHERE user_id = ?) RETURNING file
                """).param(userId).query(UUID.class).list());
        // 확인 기록은 날짜와 응답만 남긴다. 직접 적은 글은 지운다 (docs/17)
        jdbc.sql("UPDATE status_checks SET note = NULL WHERE review_id IN (SELECT id FROM reviews WHERE user_id = ?)")
                .param(userId).update();
        // 신고와 고치기 요청은 이유만 남긴다. 보낸 사람은 외래 키가 비운다
        jdbc.sql("UPDATE reports SET note = NULL WHERE user_id = ? AND note IS NOT NULL").param(userId).update();
        // 나만 기다리던 찾기 요청은 글까지 지운다. 함께 기다리는 사람이 있으면 남긴다.
        // 먼저 잠가야 그사이 함께 기다리기 시작한 사람을 다음 문장에서 본다
        jdbc.sql("""
                SELECT id FROM place_requests WHERE id IN (SELECT request_id FROM place_request_waiters WHERE user_id = ?)
                ORDER BY id FOR UPDATE
                """).param(userId).query(Integer.class).list();
        jdbc.sql("""
                DELETE FROM place_requests r USING place_request_waiters me
                WHERE me.request_id = r.id AND me.user_id = ? AND NOT EXISTS (
                    SELECT 1 FROM place_request_waiters w WHERE w.request_id = r.id AND w.user_id <> me.user_id)
                """).param(userId).update();
        jdbc.sql("DELETE FROM user_consents WHERE user_id = ?").param(userId).update();
        jdbc.sql("DELETE FROM user_logins WHERE user_id = ?").param(userId).update();
        jdbc.sql("DELETE FROM users WHERE id = ?").param(userId).update();
    }
}
