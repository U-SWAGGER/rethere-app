package com.rethere.user;

import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 관리자가 계정을 정지하고 푼다 [결정, 2026-12-29]. 기한은 없고, 고객센터로 문의를 받으면 관리자가 판단해서 푼다.
 * 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다. 정지한 사람은 CurrentUser가 로그인하지 않은 것으로 다룬다.
 */
@RestController
@RequestMapping("/api/admin/users")
class AdminUserController {

    static final int REASON_MAX = 200;
    private static final int LIST_MAX = 50;

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    AdminUserController(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /** blockedAt과 blockedReason은 정지했을 때만 있다. */
    record Account(int id, String nickname, Instant joinedAt, boolean admin, Instant blockedAt, String blockedReason) {
    }

    record BlockInput(String reason) {
    }

    private record Target(boolean admin, boolean blocked) {
    }

    /** q가 비어 있으면 정지한 계정을, 아니면 번호가 같거나 이름에 q가 들어 있는 계정을 준다. 가입한 사람만 50명까지다. */
    @GetMapping
    List<Account> list(@RequestParam(defaultValue = "") String q) {
        return jdbc.sql("""
                SELECT id, nickname, joined_at, role = 'ADMIN' AS admin, blocked_at, blocked_reason FROM users
                WHERE joined_at IS NOT NULL
                AND CASE WHEN :q = '' THEN blocked_at IS NOT NULL
                    ELSE id::text = :q OR strpos(lower(nickname), lower(:q)) > 0 END
                ORDER BY id::text = :q DESC, blocked_at DESC NULLS LAST, id DESC LIMIT :max
                """).param("q", q.strip()).param("max", LIST_MAX).query(Account.class).list();
    }

    /** 까닭은 1자부터 200자까지다. 관리자이거나 이미 정지했으면 409, 가입하지 않았거나 없으면 404다. */
    @PostMapping("/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void block(@PathVariable int id, @RequestBody BlockInput request) {
        String reason = request.reason() == null ? "" : request.reason().replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        if (reason.matches("[\\s\\p{Z}\\p{Cf}]*") || reason.matches("(?s).*[\\p{Cc}\\p{Cs}].*")
                || reason.length() > REASON_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "까닭은 한 줄로 1자부터 200자까지다");
        }
        Target target = lock(id);
        if (target.admin() || target.blocked()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "관리자이거나 이미 정지한 계정이다");
        }
        jdbc.sql("UPDATE users SET blocked_at = now(), blocked_reason = ? WHERE id = ?").params(reason, id).update();
        jdbc.sql("""
                INSERT INTO change_logs (user_id, table_name, row_id, column_name, new_value)
                VALUES (?, 'users', ?, 'blocked_at', now()::text)
                """).params(currentUser.get().getId(), id).update();
    }

    /** 정지하지 않은 계정이면 409다. */
    @PostMapping("/{id}/unblock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void unblock(@PathVariable int id) {
        if (!lock(id).blocked()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "정지한 계정이 아니다");
        }
        // 까닭은 이력에 남기지 않는다. 풀거나 탈퇴하면 없어져야 한다 (docs/17)
        jdbc.sql("""
                INSERT INTO change_logs (user_id, table_name, row_id, column_name, old_value)
                SELECT ?, 'users', id, 'blocked_at', blocked_at::text FROM users WHERE id = ?
                """).params(currentUser.get().getId(), id).update();
        jdbc.sql("UPDATE users SET blocked_at = NULL, blocked_reason = NULL WHERE id = ?").param(id).update();
    }

    private Target lock(int id) {
        return jdbc.sql("""
                SELECT role = 'ADMIN' AS admin, blocked_at IS NOT NULL AS blocked FROM users
                WHERE id = ? AND joined_at IS NOT NULL FOR UPDATE
                """).param(id).query(Target.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
