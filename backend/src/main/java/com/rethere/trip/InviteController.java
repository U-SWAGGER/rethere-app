package com.rethere.trip;

import com.rethere.notification.NotificationSender;
import com.rethere.notification.NotificationType;
import com.rethere.user.CurrentUser;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 일행 초대. 만든 사람만 부르고, 받은 사람이 로그인하고 수락하면 일행이 된다.
 * 링크는 받은 사람 누구나, 친구 초대는 그 친구만 수락한다. 둘 다 7일 뒤에 끝나고, 한쪽이 끝나도 다른 쪽은 남는다.
 */
@RestController
class InviteController {

    static final int VALID_DAYS = 7;

    // 끝났거나 지운 여행의 링크는 없는 것과 같다
    private static final String OPEN = " invite_key::text = ? AND invite_expires_at > now() AND deleted_at IS NULL ";

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final TripAccess access;
    private final TripLock lock;
    private final NotificationSender notifications;

    InviteController(JdbcClient jdbc, CurrentUser currentUser, TripAccess access, TripLock lock,
            NotificationSender notifications) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.access = access;
        this.lock = lock;
        this.notifications = notifications;
    }

    /** renew가 참이면 쓸 수 있는 링크가 있어도 새로 만든다. 비워도 된다. */
    record InviteInput(Boolean renew) {
    }

    record InviteLink(UUID key, OffsetDateTime expiresAt) {
    }

    /** 수락하기 전에는 누구나 보는 것이다. 여행 제목과 초대한 사람 말고는 여행에 대한 것을 넣지 않는다. 이미 수락한 친구 초대는 expiresAt이 null이다. */
    record Invite(String title, String inviterName, OffsetDateTime expiresAt) {
    }

    record Accepted(int tripId) {
    }

    /** NONE은 부를 수 있는 친구(기간이 끝난 사람도), INVITED는 이미 부른 친구, LEFT는 나갔지만 정산에 남아 있어서 링크로만 부르는 친구다. */
    enum State { NONE, INVITED, LEFT }

    /** id는 사용자가 아니라 friendships의 번호다. */
    record Friend(Integer id, String nickname, State state) {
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
        return join(tripId, currentUser.get().getId());
    }

    /** 부를 친구를 고르는 목록. 이미 참여한 친구는 뺀다. */
    @GetMapping("/api/trips/{tripId}/invites/friends")
    List<Friend> friends(@PathVariable int tripId) {
        access.requireOwner(tripId);
        return jdbc.sql("""
                SELECT f.id, u.nickname, CASE WHEN m.status = 'INVITED' AND m.invited_until > now() THEN 'INVITED'
                    WHEN m.status = 'LEFT' AND m.in_settlement THEN 'LEFT' ELSE 'NONE' END AS state
                FROM friendships f
                JOIN users u ON u.id = CASE WHEN f.requester_id = :me THEN f.receiver_id ELSE f.requester_id END
                LEFT JOIN trip_members m ON m.trip_id = :trip AND m.user_id = u.id
                WHERE :me IN (f.requester_id, f.receiver_id) AND f.accepted_at IS NOT NULL
                    AND m.status IS DISTINCT FROM 'JOINED'
                ORDER BY u.nickname, f.id
                """).param("trip", tripId).param("me", currentUser.get().getId()).query(Friend.class).list();
    }

    /**
     * 친구를 부르고 알린다. 이미 불렀으면 기간이 끝난 뒤에만 다시 부르고 알린다. 내 친구가 아니면 404다.
     * 이미 일행이거나, 나갔지만 정산에 남아 있으면 409다. 정산에 남은 사람을 초대 상태로 바꾸면 나눈 금액이 달라진다.
     */
    @PostMapping("/api/trips/{tripId}/invites/friends/{friendId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void inviteFriend(@PathVariable int tripId, @PathVariable int friendId) {
        lock.requireMember(tripId);
        access.requireOwner(tripId);
        int me = currentUser.get().getId();
        // 탈퇴하는 중이면 기다렸다가 404가 된다
        int friend = jdbc.sql("""
                SELECT u.id FROM friendships f
                JOIN users u ON u.id = CASE WHEN f.requester_id = :me THEN f.receiver_id ELSE f.requester_id END
                WHERE f.id = :id AND :me IN (f.requester_id, f.receiver_id) AND f.accepted_at IS NOT NULL
                FOR KEY SHARE OF u
                """).param("id", friendId).param("me", me).query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        int invited = jdbc.sql("""
                INSERT INTO trip_members AS m (trip_id, user_id, status, record_key, invited_until)
                VALUES (?, ?, 'INVITED', gen_random_uuid(), now() + make_interval(days => ?))
                ON CONFLICT (trip_id, user_id) DO UPDATE SET status = 'INVITED', invited_until = EXCLUDED.invited_until
                WHERE (m.status = 'LEFT' AND NOT m.in_settlement)
                    OR (m.status = 'INVITED' AND (m.invited_until > now()) IS NOT TRUE)
                """).params(tripId, friend, VALID_DAYS).update();
        if (invited > 0) {
            notifications.send(friend, NotificationType.TRIP_INVITE, tripId, me);
        } else if (!"INVITED".equals(status(tripId, friend))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 일행이거나 정산에 남아 있는 사람이다");
        }
    }

    /** 내가 받은 친구 초대. 부르지 않았거나, 취소했거나, 기간이 끝났으면 404다. 이미 수락했으면 그대로 보인다. */
    @GetMapping("/api/trips/{tripId}/invites/me")
    Invite mine(@PathVariable int tripId) {
        return jdbc.sql("""
                SELECT t.title, u.nickname AS inviter_name, CASE me.status WHEN 'INVITED' THEN me.invited_until END AS expires_at
                FROM trips t JOIN trip_members me ON me.trip_id = t.id AND me.user_id = ?
                    AND (me.status = 'JOINED' OR me.status = 'INVITED' AND me.invited_until > now())
                JOIN trip_members m ON m.trip_id = t.id AND m.role = 'OWNER' JOIN users u ON u.id = m.user_id
                WHERE t.id = ? AND t.deleted_at IS NULL
                """).params(currentUser.get().getId(), tripId).query(Invite.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/api/trips/{tripId}/invites/me/accept")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Accepted acceptMine(@PathVariable int tripId) {
        // 초대받지 않은 사람이 남의 여행을 잠그지 못하게 먼저 보고, 잠근 뒤에 다시 본다. 기다리는 사이에 취소했으면 404다
        mine(tripId);
        jdbc.sql("SELECT id FROM trips WHERE id = ? FOR NO KEY UPDATE").param(tripId).query(Integer.class).optional();
        mine(tripId);
        return join(tripId, currentUser.get().getId());
    }

    private String status(int tripId, int userId) {
        return jdbc.sql("SELECT status FROM trip_members WHERE trip_id = ? AND user_id = ?").params(tripId, userId)
                .query(String.class).single();
    }

    /** 여행의 줄을 잠근 뒤에 부른다. */
    private Accepted join(int tripId, int me) {
        int joined = jdbc.sql("""
                INSERT INTO trip_members (trip_id, user_id, status, joined_at, record_key)
                VALUES (?, ?, 'JOINED', now(), gen_random_uuid())
                ON CONFLICT (trip_id, user_id) DO UPDATE SET status = 'JOINED', joined_at = now(), left_at = NULL,
                    in_settlement = true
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
