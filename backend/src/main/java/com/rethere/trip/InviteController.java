package com.rethere.trip;

import com.rethere.notification.NotificationSender;
import com.rethere.notification.NotificationType;
import com.rethere.user.CurrentUser;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 초대 링크. 만든 사람이 보내고, 받은 사람이 로그인하고 수락하면 일행이 된다. */
@RestController
class InviteController {

    static final int VALID_DAYS = 7;

    // 끝났거나 지운 여행의 링크는 없는 것과 같다
    private static final String OPEN = " invite_key::text = ? AND invite_expires_at > now() AND deleted_at IS NULL ";

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final TripAccess access;
    private final NotificationSender notifications;

    InviteController(JdbcClient jdbc, CurrentUser currentUser, TripAccess access, NotificationSender notifications) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.access = access;
        this.notifications = notifications;
    }

    /** renew가 참이면 쓸 수 있는 링크가 있어도 새로 만든다. 비워도 된다. */
    record InviteInput(Boolean renew) {
    }

    record InviteLink(UUID key, OffsetDateTime expiresAt) {
    }

    /** 수락하기 전에는 누구나 보는 것이다. 여행 제목과 초대한 사람 말고는 여행에 대한 것을 넣지 않는다. */
    record Invite(String title, String inviterName, OffsetDateTime expiresAt) {
    }

    record Accepted(int tripId) {
    }

    /** 쓸 수 있는 링크가 있으면 그대로 준다. 창을 다시 열었다고 이미 보낸 링크가 끝나지 않게 한다. */
    @PostMapping("/api/trips/{tripId}/invites")
    InviteLink create(@PathVariable int tripId, @RequestBody(required = false) InviteInput request) {
        access.requireOwner(tripId);
        return jdbc.sql("""
                UPDATE trips t SET
                    invite_key = CASE WHEN n.needed THEN gen_random_uuid() ELSE invite_key END,
                    invite_expires_at = CASE WHEN n.needed THEN now() + make_interval(days => :valid) ELSE invite_expires_at END
                FROM (SELECT id, :renew OR invite_expires_at IS NULL OR invite_expires_at <= now() AS needed
                      FROM trips WHERE id = :id FOR NO KEY UPDATE) n
                WHERE t.id = n.id AND deleted_at IS NULL
                RETURNING invite_key AS key, invite_expires_at AS expires_at
                """).param("id", tripId).param("valid", VALID_DAYS).param("renew", request != null && Boolean.TRUE.equals(request.renew()))
                .query(InviteLink.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** 초대한 사람은 지금 그 여행을 만든 사람이다. 만든 사람이 탈퇴하면 이어받은 사람이 된다. */
    @GetMapping("/api/invites/{key}")
    Invite get(@PathVariable String key) {
        return jdbc.sql("""
                SELECT t.title, u.nickname AS inviter_name, t.invite_expires_at AS expires_at
                FROM trips t JOIN trip_members m ON m.trip_id = t.id AND m.role = 'OWNER' JOIN users u ON u.id = m.user_id
                WHERE""" + OPEN).param(key).query(Invite.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /**
     * 이미 일행이면 아무것도 바꾸지 않고 여행 번호만 준다. 나갔던 사람은 있던 줄로 돌아와서 적어 둔 지출과 메모가 이어진다.
     * 참여한 일행은 모두 똑같이 나누므로, 정산에서 빠졌던 사람도 다시 들어간다.
     */
    @PostMapping("/api/invites/{key}/accept")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Accepted accept(@PathVariable String key) {
        // 여행의 줄부터 잠근다 (docs/18). 기다리는 사이에 새 링크를 만들었거나 여행을 지웠으면 조건을 다시 보고 404가 된다
        int tripId = jdbc.sql("SELECT id FROM trips WHERE" + OPEN + "FOR NO KEY UPDATE").param(key)
                .query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        int me = currentUser.get().getId();
        int joined = jdbc.sql("""
                INSERT INTO trip_members (trip_id, user_id, status, joined_at, record_key)
                VALUES (?, ?, 'JOINED', now(), gen_random_uuid())
                ON CONFLICT (trip_id, user_id) DO UPDATE SET status = 'JOINED', joined_at = now(), in_settlement = true
                WHERE trip_members.status <> 'JOINED'
                """).params(tripId, me).update();
        if (joined > 0) {
            int owner = jdbc.sql("SELECT user_id FROM trip_members WHERE trip_id = ? AND role = 'OWNER'").param(tripId)
                    .query(Integer.class).single();
            notifications.send(owner, NotificationType.TRIP_JOINED, tripId, me);
        }
        return new Accepted(tripId);
    }
}
