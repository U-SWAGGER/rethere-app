package com.rethere.trip;

import com.rethere.notification.NotificationSender;
import com.rethere.notification.NotificationType;
import com.rethere.user.CurrentUser;
import com.rethere.user.User;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
 * 일행 초대. 만든 사람만 친구를 고르거나 고유 코드(친구 코드)를 적어 부른다. 알림을 받은 그 사람만 수락하고, 7일 뒤에 끝난다.
 * 링크로 부르는 것은 없앴다 (#224).
 */
@RestController
class InviteController {

    static final int VALID_DAYS = 7;

    /** 고유 코드로 부르는 것과 없는 코드를 적는 것은 저마다 하루에 이만큼까지다. */
    static final int DAILY_MAX = 10;

    /** 아직 수락할 수 있는 초대인가. m은 trip_members다. 나갔지만 정산에 남은 사람은 LEFT인 채로 부른다. */
    static final String PENDING = "(m.status = 'INVITED' AND m.invited_until > now()"
            + " OR m.status = 'LEFT' AND m.in_settlement AND m.reinvited_until > now())";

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

    record CodeInput(String code) {
    }

    /** sent가 거짓이면 이미 불러서 답을 기다리는 사람이다. */
    record Invited(String nickname, boolean sent) {
    }

    private record Found(Integer id, String nickname) {
    }

    private record Counts(int sent, int missed) {
    }

    /** 수락하기 전에 보는 것이다. 여행 제목과 초대한 사람 말고는 여행에 대한 것을 넣지 않는다. 이미 수락했으면 expiresAt이 null이다. */
    record Invite(String title, String inviterName, OffsetDateTime expiresAt) {
    }

    record Accepted(int tripId) {
    }

    /** NONE은 부를 수 있는 친구(나갔거나 기간이 끝난 사람도), INVITED는 이미 부른 친구다. */
    enum State { NONE, INVITED }

    /** id는 사용자가 아니라 friendships의 번호다. */
    record Friend(Integer id, String nickname, State state) {
    }

    /** 부를 친구를 고르는 목록. 이미 참여한 친구는 뺀다. */
    @GetMapping("/api/trips/{tripId}/invites/friends")
    List<Friend> friends(@PathVariable int tripId) {
        access.requireOwner(tripId);
        return jdbc.sql("""
                SELECT f.id, u.nickname, CASE WHEN %s THEN 'INVITED' ELSE 'NONE' END AS state
                FROM friendships f
                JOIN users u ON u.id = CASE WHEN f.requester_id = :me THEN f.receiver_id ELSE f.requester_id END
                LEFT JOIN trip_members m ON m.trip_id = :trip AND m.user_id = u.id
                WHERE :me IN (f.requester_id, f.receiver_id) AND f.accepted_at IS NOT NULL
                    AND m.status IS DISTINCT FROM 'JOINED'
                ORDER BY u.nickname, f.id
                """.formatted(PENDING)).param("trip", tripId).param("me", currentUser.get().getId()).query(Friend.class).list();
    }

    /**
     * 친구를 부르고 알린다. 이미 불렀으면 기간이 끝난 뒤에만 다시 부르고 알린다. 내 친구가 아니면 404, 이미 일행이면 409다.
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
        invite(tripId, friend, me);
    }

    /**
     * 고유 코드로 부르고 알린다. 친구가 아니어도 된다. 모양이 틀렸거나 내 코드면 400, 이미 일행이면 409다.
     * 보낸 횟수나 없는 코드를 적은 횟수가 하루 한도에 닿으면, 코드가 맞는지 알려 주지 않고 429다.
     */
    @PostMapping("/api/trips/{tripId}/invites")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResponseEntity<Invited> inviteByCode(@PathVariable int tripId, @RequestBody CodeInput request) {
        lock.requireMember(tripId);
        access.requireOwner(tripId);
        User me = currentUser.get();
        String code = request.code() == null ? "" : request.code().strip().toUpperCase(Locale.ROOT);
        // 닉네임 태그는 여섯 자리라서 여기서 걸린다
        if (!code.matches("[A-HJ-NP-Z2-9]{8}") || code.equals(me.getFriendCode())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "부를 수 없는 코드다");
        }
        Counts today = lockCounts(me.getId());
        if (today.sent() >= DAILY_MAX || today.missed() >= DAILY_MAX) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "오늘은 더 부를 수 없다");
        }
        // 탈퇴하는 중이면 기다렸다가 404가 된다
        Found found = jdbc.sql("SELECT id, nickname FROM users WHERE friend_code = ? FOR KEY SHARE").param(code)
                .query(Found.class).optional().orElse(null);
        if (found == null) {
            count(me.getId(), "missed");
            // 예외를 던지면 센 것까지 취소된다
            return ResponseEntity.notFound().build();
        }
        boolean sent = invite(tripId, found.id(), me.getId());
        if (sent) {
            count(me.getId(), "sent");
        }
        return ResponseEntity.ok(new Invited(found.nickname(), sent));
    }

    /** 오늘 센 것. 같은 사람이 한꺼번에 여러 번 보내도 한도를 넘지 않게 줄을 잠근다. 날이 바뀌었으면 0부터다. */
    private Counts lockCounts(int userId) {
        return jdbc.sql("""
                INSERT INTO invite_counts AS c (user_id, day, sent, missed)
                VALUES (?, (now() AT TIME ZONE 'Asia/Seoul')::date, 0, 0)
                ON CONFLICT (user_id) DO UPDATE SET day = EXCLUDED.day,
                    sent = CASE WHEN c.day = EXCLUDED.day THEN c.sent ELSE 0 END,
                    missed = CASE WHEN c.day = EXCLUDED.day THEN c.missed ELSE 0 END
                RETURNING sent, missed
                """).param(userId).query(Counts.class).single();
    }

    private void count(int userId, String column) {
        jdbc.sql("UPDATE invite_counts SET %1$s = %1$s + 1 WHERE user_id = ?".formatted(column)).param(userId).update();
    }

    /**
     * 여행의 줄을 잠근 뒤에 부른다. 이미 일행이면 409다. 정산에 남은 사람은 LEFT인 채로 불러서 수락하기 전까지 나눈 금액이 그대로다.
     *
     * @return 새로 불렀는가. 거짓이면 이미 불러서 답을 기다리는 사람이고 다시 알리지 않는다
     */
    private boolean invite(int tripId, int userId, int me) {
        int invited = jdbc.sql("""
                INSERT INTO trip_members AS m (trip_id, user_id, status, record_key, invited_until)
                VALUES (?, ?, 'INVITED', gen_random_uuid(), now() + make_interval(days => ?))
                ON CONFLICT (trip_id, user_id) DO UPDATE SET
                    status = CASE WHEN m.status = 'LEFT' AND m.in_settlement THEN 'LEFT' ELSE 'INVITED' END,
                    invited_until = EXCLUDED.invited_until,
                    reinvited_until = CASE WHEN m.status = 'LEFT' AND m.in_settlement THEN EXCLUDED.invited_until END
                WHERE m.status IN ('LEFT', 'INVITED') AND %s IS NOT TRUE
                """.formatted(PENDING)).params(tripId, userId, VALID_DAYS).update();
        if (invited > 0) {
            notifications.send(userId, NotificationType.TRIP_INVITE, tripId, me);
        } else if ("JOINED".equals(status(tripId, userId))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 일행이다");
        }
        return invited > 0;
    }

    /** 내가 받은 초대. 부르지 않았거나, 취소했거나, 기간이 끝났으면 404다. 이미 수락했으면 그대로 보인다. */
    @GetMapping("/api/trips/{tripId}/invites/me")
    Invite mine(@PathVariable int tripId) {
        return jdbc.sql("""
                SELECT t.title, u.nickname AS inviter_name, CASE m.status WHEN 'INVITED' THEN m.invited_until
                    WHEN 'LEFT' THEN m.reinvited_until END AS expires_at
                FROM trips t JOIN trip_members m ON m.trip_id = t.id AND m.user_id = ? AND (m.status = 'JOINED' OR %s)
                JOIN trip_members o ON o.trip_id = t.id AND o.role = 'OWNER' JOIN users u ON u.id = o.user_id
                WHERE t.id = ? AND t.deleted_at IS NULL
                """.formatted(PENDING)).params(currentUser.get().getId(), tripId).query(Invite.class).optional()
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

    /**
     * 여행의 줄을 잠근 뒤에 부른다. 이미 일행이면 아무것도 바꾸지 않는다. 나갔던 사람은 있던 줄로 돌아와서 적어 둔 지출과 메모가 이어진다.
     * 참여한 일행은 모두 똑같이 나누므로, 정산에서 빠졌던 사람도 다시 들어간다.
     */
    private Accepted join(int tripId, int me) {
        int joined = jdbc.sql("""
                INSERT INTO trip_members (trip_id, user_id, status, joined_at, record_key)
                VALUES (?, ?, 'JOINED', now(), gen_random_uuid())
                ON CONFLICT (trip_id, user_id) DO UPDATE SET status = 'JOINED', joined_at = now(), left_at = NULL, reinvited_until = NULL,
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
