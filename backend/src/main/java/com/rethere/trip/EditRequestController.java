package com.rethere.trip;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rethere.notification.NotificationSender;
import com.rethere.notification.NotificationType;
import com.rethere.user.CurrentUser;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 편집 요청(#225). 보기 링크를 받은 사람이 요청하고, 만든 사람이 승인하면 일행이 된다.
 * 승인하기 전에는 보기 링크로 보는 것 말고 아무것도 더 볼 수 없다. 거절은 알림을 보내지 않고 요청한 사람의 화면에만 보인다.
 */
@RestController
class EditRequestController {

    /** 거절당하거나 내보내진 사람이 다시 요청할 수 있는 횟수. */
    static final int MAX_RETRIES = 3;

    /** 다시 요청하는 것으로 센다: 거절당했거나, 일행이었다가 나갔다. 초대만 받았다가 취소된 사람은 left_at이 없다. */
    private static final String AGAIN = "(r.status = 'REJECTED' OR m.status = 'LEFT' AND m.left_at IS NOT NULL)";

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final TripAccess access;
    private final TripLock lock;
    private final TripJoin trips;
    private final NotificationSender notifications;

    EditRequestController(JdbcClient jdbc, CurrentUser currentUser, TripAccess access, TripLock lock, TripJoin trips,
            NotificationSender notifications) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.access = access;
        this.lock = lock;
        this.trips = trips;
        this.notifications = notifications;
    }

    enum State { NONE, PENDING, REJECTED, JOINED }

    /**
     * 요청한 사람에게 보이는 것이다. 만든 사람이 누구인지는 넣지 않는다.
     *
     * @param canAsk 지금 요청할 수 있는가. 기다리는 중이거나, 이미 일행이거나, 횟수를 다 썼으면 거짓이다
     * @param tripId 이미 일행일 때만 준다. 그 밖에는 여행 번호도 알리지 않는다
     */
    record Mine(State state, boolean canAsk, @JsonInclude(JsonInclude.Include.NON_NULL) Integer tripId) {
    }

    /** id는 사용자가 아니라 요청의 번호다. tag는 닉네임이 같은 사람을 구분한다 (#226). */
    record EditRequest(Integer id, String nickname, String tag, OffsetDateTime requestedAt) {
    }

    private record Now(String member, String request, boolean again, int retries) {
    }

    private record Target(Integer userId, String status) {
    }

    @GetMapping("/api/shared/{key}/edit-request")
    Mine mine(@PathVariable String key) {
        return mine(find(key, ""), currentUser.get().getId());
    }

    /** 이미 기다리는 중이거나 일행이면 아무것도 바꾸지 않고 지금 상태를 준다. 다시 요청할 횟수를 다 썼으면 429다. */
    @PostMapping("/api/shared/{key}/edit-request")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Mine ask(@PathVariable String key) {
        int me = currentUser.get().getId();
        // 여행의 줄부터 잠근다 (docs/18). 두 번 눌러도 한 번만 알리고, 승인과 겹쳐도 순서대로 된다
        int tripId = find(key, " FOR NO KEY UPDATE");
        lockUser(me);
        Now now = now(tripId, me);
        if ("JOINED".equals(now.member()) || "PENDING".equals(now.request())) {
            return mine(tripId, me);
        }
        if (now.again() && now.retries() >= MAX_RETRIES) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "다시 요청할 수 있는 횟수를 다 썼다");
        }
        jdbc.sql("""
                INSERT INTO trip_edit_requests (trip_id, user_id, status, retries, requested_at)
                VALUES (:trip, :me, 'PENDING', :retries, now())
                ON CONFLICT (trip_id, user_id) DO UPDATE SET status = 'PENDING', retries = EXCLUDED.retries,
                    requested_at = EXCLUDED.requested_at
                """).param("trip", tripId).param("me", me).param("retries", now.retries() + (now.again() ? 1 : 0)).update();
        notifications.send(trips.owner(tripId), NotificationType.EDIT_REQUESTED, tripId, me);
        return mine(tripId, me);
    }

    /** 답을 기다리는 요청. 먼저 요청한 사람부터다. */
    @GetMapping("/api/trips/{tripId}/edit-requests")
    List<EditRequest> list(@PathVariable int tripId) {
        access.requireOwner(tripId);
        return jdbc.sql("""
                SELECT r.id, u.nickname, u.tag, r.requested_at FROM trip_edit_requests r JOIN users u ON u.id = r.user_id
                WHERE r.trip_id = ? AND r.status = 'PENDING' ORDER BY r.requested_at, r.id
                """).param(tripId).query(EditRequest.class).list();
    }

    /** 일행에 넣고 요청한 사람에게 알린다. 이미 승인했으면 아무것도 바꾸지 않고, 이미 거절했으면 409다. */
    @PostMapping("/api/trips/{tripId}/edit-requests/{id}/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void approve(@PathVariable int tripId, @PathVariable int id) {
        Target target = lockTarget(tripId, id);
        if (target.status().equals("REJECTED")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 거절했다");
        }
        if (target.status().equals("PENDING") && trips.join(tripId, target.userId())) {
            notifications.send(target.userId(), NotificationType.EDIT_APPROVED, tripId, currentUser.get().getId());
        }
    }

    /** 알리지 않는다 [결정, 2026-12-30]. 이미 거절했으면 아무것도 바꾸지 않고, 이미 승인했으면 409다. */
    @PostMapping("/api/trips/{tripId}/edit-requests/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reject(@PathVariable int tripId, @PathVariable int id) {
        if (lockTarget(tripId, id).status().equals("APPROVED")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 승인했다");
        }
        jdbc.sql("UPDATE trip_edit_requests SET status = 'REJECTED' WHERE id = ?").param(id).update();
    }

    /** 만든 사람인지 보고, 여행 → 요청한 사용자 순서로 잠근 뒤에 상태를 읽는다. 다른 여행의 요청이면 404다. */
    private Target lockTarget(int tripId, int id) {
        lock.requireMember(tripId);
        access.requireOwner(tripId);
        String sql = "SELECT user_id, status FROM trip_edit_requests WHERE id = ? AND trip_id = ?";
        // 탈퇴하는 중이면 기다렸다가 404가 된다
        jdbc.sql(sql).params(id, tripId).query(Target.class).optional().ifPresent(t -> lockUser(t.userId()));
        return jdbc.sql(sql).params(id, tripId).query(Target.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** 요청의 줄보다 먼저 잠근다. 탈퇴는 사용자를 잠근 뒤에 요청을 지우므로 순서가 다르면 서로 기다린다. */
    private void lockUser(int userId) {
        jdbc.sql("SELECT id FROM users WHERE id = ? FOR KEY SHARE").param(userId).query(Integer.class).optional();
    }

    private Mine mine(int tripId, int me) {
        Now now = now(tripId, me);
        if ("JOINED".equals(now.member())) {
            return new Mine(State.JOINED, false, tripId);
        }
        // 승인됐다가 나간 사람은 처음과 같다
        State state = now.request() == null || now.request().equals("APPROVED") ? State.NONE : State.valueOf(now.request());
        return new Mine(state, state != State.PENDING && !(now.again() && now.retries() >= MAX_RETRIES), null);
    }

    private Now now(int tripId, int me) {
        return jdbc.sql("""
                SELECT m.status AS member, r.status AS request, COALESCE(%s, false) AS again, COALESCE(r.retries, 0) AS retries
                FROM (SELECT :trip AS trip_id, :me AS user_id) x
                LEFT JOIN trip_members m ON m.trip_id = x.trip_id AND m.user_id = x.user_id
                LEFT JOIN trip_edit_requests r ON r.trip_id = x.trip_id AND r.user_id = x.user_id
                """.formatted(AGAIN)).param("trip", tripId).param("me", me).query(Now.class).single();
    }

    /** 없는 키, 모양이 틀린 키, 지운 여행의 키는 모두 404다. */
    private int find(String key, String lock) {
        return jdbc.sql("SELECT id FROM trips WHERE share_key::text = ? AND deleted_at IS NULL" + lock).param(key)
                .query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
