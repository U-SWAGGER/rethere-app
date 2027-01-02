package com.rethere.notification;

import com.rethere.user.CurrentUser;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 내 알림함. */
@RestController
@RequestMapping("/api/notifications")
class NotificationController {

    /** 최근 것만 보여준다. 더 오래된 것은 읽지 않았어도 나오지 않는다. */
    static final int MAX = 50;

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    NotificationController(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /**
     * targetId가 무엇의 번호인지는 {@link NotificationType}에 있다. title은 여행, 작품, 장소의 이름이나 소식의 제목이고, 없으면 null이다.
     * logKey는 리뷰 요청에만 있고, 그 여행의 내 기록 주소에 쓴다. note와 path는 새 소식에만 있다.
     */
    record Notification(Integer id, NotificationType type, Integer targetId, String title, String logKey,
            String note, String path, String actorName, OffsetDateTime at, boolean read) {
    }

    record ReadInput(List<Integer> ids) {
    }

    /**
     * 최근 것부터 준다. 눌러도 볼 수 없는 것은 뺀다: 지운 여행, 나갔거나 초대가 끝났거나 취소된 여행, 취소하거나 끊은 친구,
     * 그 뒤에 숨긴 장소.
     * 그래서 볼 수 없게 된 여행의 이름도 나가지 않는다.
     */
    @GetMapping
    List<Notification> list() {
        return jdbc.sql("""
                SELECT n.id, n.type, n.target_id, COALESCE(t.title, w.title, p.name, r.work_title, s.title) AS title,
                       s.note, s.path, a.nickname AS actor_name,
                       (SELECT m.record_key::text FROM trip_members m WHERE n.type = 'REVIEW_REQUEST'
                           AND m.trip_id = t.id AND m.user_id = n.user_id) AS log_key,
                       n.send_at AS at, n.read_at IS NOT NULL AS read
                FROM notifications n
                LEFT JOIN users a ON a.id = n.actor_id
                LEFT JOIN trips t ON n.type IN ('REVIEW_REQUEST', 'TRIP_INVITE', 'TRIP_JOINED', 'TRIP_EDITED',
                        'TRIP_HANDED_OVER', 'EDIT_REQUESTED', 'EDIT_APPROVED') AND t.id = n.target_id AND t.deleted_at IS NULL AND EXISTS (
                        SELECT 1 FROM trip_members m WHERE m.trip_id = t.id AND m.user_id = n.user_id
                            AND (m.status = 'JOINED' OR n.type = 'TRIP_INVITE' AND (
                                m.status = 'INVITED' AND m.invited_until > now()
                                OR m.status = 'LEFT' AND m.in_settlement AND m.reinvited_until > now())))
                LEFT JOIN works w ON n.type = 'ANNIVERSARY' AND w.id = n.target_id
                LEFT JOIN friendships f ON n.type = 'FRIEND_REQUEST' AND f.requester_id = n.actor_id
                    AND f.receiver_id = n.user_id
                LEFT JOIN places p ON n.type = 'REQUEST_DONE' AND p.id = n.target_id AND p.visibility <> '숨김'
                    AND (p.location_visibility = 'EXACT' OR COALESCE(p.notice, '') <> '')
                LEFT JOIN place_requests r ON n.type = 'REQUEST_CLOSED' AND r.id = n.target_id
                LEFT JOIN news s ON n.type = 'NEWS' AND s.id = n.target_id
                WHERE n.user_id = ? AND n.send_at <= now() AND (n.type = 'NEWS_AGREED'
                    OR COALESCE(t.id, w.id, f.id, p.id, r.id, s.id) IS NOT NULL)
                ORDER BY n.send_at DESC, n.id DESC LIMIT ?
                """).params(currentUser.get().getId(), MAX).query(Notification.class).list();
    }

    /** 화면에 보인 것만 읽음으로 바꾼다. 그사이 새로 온 알림은 그대로 둔다. 내 것이 아닌 번호는 무시한다. */
    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@RequestBody ReadInput input) {
        List<Integer> ids = input.ids();
        if (ids == null || ids.isEmpty() || ids.size() > MAX || ids.contains(null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "알림 번호를 1개부터 " + MAX + "개까지 보낸다");
        }
        jdbc.sql("""
                UPDATE notifications SET read_at = now()
                WHERE user_id = :me AND id IN (:ids) AND read_at IS NULL AND send_at <= now()
                """).param("me", currentUser.get().getId()).param("ids", ids).update();
    }
}
