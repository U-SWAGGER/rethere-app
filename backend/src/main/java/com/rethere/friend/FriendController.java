package com.rethere.friend;

import com.rethere.notification.NotificationSender;
import com.rethere.notification.NotificationType;
import com.rethere.user.CurrentUser;
import com.rethere.user.User;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 친구. 친구여도 초대하지 않은 일정은 볼 수 없다. 여기 있는 것을 권한 확인에 쓰지 않는다.
 * 주소의 번호는 사용자가 아니라 friendships의 줄이다. 내 것이 아니면 없는 것과 똑같이 404다.
 */
@RestController
@RequestMapping("/api/friends")
class FriendController {

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final NotificationSender notifications;

    FriendController(JdbcClient jdbc, CurrentUser currentUser, NotificationSender notifications) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.notifications = notifications;
    }

    /** RECEIVED는 받은 요청, SENT는 보낸 요청, FRIEND는 친구다. */
    enum State { RECEIVED, SENT, FRIEND }

    record Friend(Integer id, String nickname, State state) {
    }

    /** code는 내 친구 코드다. 다른 사람의 코드는 내보내지 않는다. */
    record Friends(String code, List<Friend> list) {
    }

    record FriendRequest(String code) {
    }

    @GetMapping
    Friends list() {
        User me = currentUser.get();
        return new Friends(me.getFriendCode(), jdbc.sql("""
                SELECT f.id, u.nickname,
                       CASE WHEN f.accepted_at IS NOT NULL THEN 'FRIEND'
                            WHEN f.receiver_id = :me THEN 'RECEIVED' ELSE 'SENT' END AS state
                FROM friendships f
                JOIN users u ON u.id = CASE WHEN f.requester_id = :me THEN f.receiver_id ELSE f.requester_id END
                WHERE f.requester_id = :me OR f.receiver_id = :me
                ORDER BY COALESCE(f.accepted_at, f.requested_at) DESC, f.id DESC
                """).param("me", me.getId()).query(Friend.class).list());
    }

    /** 없는 코드는 404, 내 코드는 400, 이미 친구이거나 어느 쪽이든 요청이 있으면 409다. */
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void request(@RequestBody FriendRequest request) {
        User me = currentUser.get();
        String code = request.code() == null ? "" : request.code().strip().toUpperCase(Locale.ROOT);
        if (code.isEmpty() || code.equals(me.getFriendCode())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "요청할 수 없는 코드다");
        }
        Integer receiver = jdbc.sql("SELECT id FROM users WHERE friend_code = ?").param(code)
                .query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "없는 코드다"));
        int added = jdbc.sql("""
                INSERT INTO friendships (requester_id, receiver_id, requested_at) VALUES (?, ?, now())
                ON CONFLICT DO NOTHING
                """).params(me.getId(), receiver).update();
        if (added == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 친구이거나 요청이 있다");
        }
        notifications.send(receiver, NotificationType.FRIEND_REQUEST, me.getId(), me.getId());
    }

    /** 요청을 받은 사람만 수락한다. */
    @PostMapping("/{id}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void accept(@PathVariable int id) {
        foundOne(jdbc.sql("""
                UPDATE friendships SET accepted_at = now()
                WHERE id = ? AND receiver_id = ? AND accepted_at IS NULL
                """).params(id, currentUser.get().getId()).update());
    }

    /** 거절, 요청 취소, 끊기. 두 사람 모두 할 수 있다. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable int id) {
        foundOne(jdbc.sql("DELETE FROM friendships WHERE id = :id AND (requester_id = :me OR receiver_id = :me)")
                .param("id", id).param("me", currentUser.get().getId()).update());
    }

    private static void foundOne(int rows) {
        if (rows == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
