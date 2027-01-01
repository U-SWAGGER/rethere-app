package com.rethere.user;

import com.rethere.global.access.AdminAccess;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * 관리자가 계정을 정지하고, 풀고, 지운다 [결정, 2026-12-29]. 기한은 없고, 고객센터로 문의를 받으면 관리자가 판단해서 푼다.
 * 주소의 {userId}는 접속 기록에 남는다 (AdminAccessLog).
 * 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다. 정지한 사람은 CurrentUser가 로그인하지 않은 것으로 다룬다.
 */
@RestController
@RequestMapping("/api/admin/users")
class AdminUserController {

    static final int REASON_MAX = 200;
    private static final int LIST_MAX = 50;

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final Withdrawal withdrawal;
    private final KakaoUnlink kakao;
    private final AdminAccess access;

    AdminUserController(JdbcClient jdbc, CurrentUser currentUser, Withdrawal withdrawal, KakaoUnlink kakao,
            AdminAccess access) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.withdrawal = withdrawal;
        this.kakao = kakao;
        this.access = access;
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
        List<Account> found = jdbc.sql("""
                SELECT id, nickname, joined_at, role = 'ADMIN' AS admin, blocked_at, blocked_reason FROM users
                WHERE joined_at IS NOT NULL
                AND CASE WHEN :q = '' THEN blocked_at IS NOT NULL
                    ELSE id::text = :q OR strpos(lower(nickname), lower(:q)) > 0 END
                ORDER BY id::text = :q DESC, blocked_at DESC NULLS LAST, id DESC LIMIT :max
                """).param("q", q.strip()).param("max", LIST_MAX).query(Account.class).list();
        access.members(found.stream().map(Account::id).toList());
        return found;
    }

    /** 까닭은 1자부터 200자까지다. 관리자이거나 이미 정지했으면 409, 가입하지 않았거나 없으면 404다. */
    @PostMapping("/{userId}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void block(@PathVariable("userId") int id, @RequestBody BlockInput request) {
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
    @PostMapping("/{userId}/unblock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void unblock(@PathVariable("userId") int id) {
        if (!lock(id).blocked()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "정지한 계정이 아니다");
        }
        // 까닭은 이력에 남기지 않는다. 풀거나 탈퇴하면 없어져야 한다 (docs/17)
        jdbc.sql("""
                INSERT INTO change_logs (user_id, table_name, row_id, column_name, old_value)
                SELECT ?, 'users', id, 'blocked_at', blocked_at::text FROM users WHERE id = ?
                """).params(currentUser.get().getId(), id).update();
        jdbc.sql("UPDATE users SET blocked_at = NULL, blocked_reason = NULL,"
                // 카카오에서 끊은 지 15일이 넘었으면 풀자마자 지워진다. 다시 로그인할 시간을 준다
                + " unlinked_at = CASE WHEN unlinked_at IS NOT NULL THEN now() END WHERE id = ?").param(id).update();
    }

    /**
     * 본인이 탈퇴한 것과 똑같이 지운다. 되돌릴 수 없어서 정지한 계정만 지운다 [제안]. 정지하지 않은 계정이면 409,
     * 카카오 연결을 끊지 못했으면 502다.
     * 만 14세 미만인 것을 알았거나, 정지된 사람이 지워 달라고 했을 때 쓴다 (docs/17).
     */
    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable("userId") int id) {
        // 탈퇴는 여행을 사용자보다 먼저 잠근다. 여기서 사용자를 먼저 잠그면 서로 기다리다 멈춘다
        boolean blocked = jdbc.sql("SELECT blocked_at IS NOT NULL FROM users WHERE id = ? AND joined_at IS NOT NULL")
                .param(id).query(Boolean.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!blocked) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "정지한 계정이 아니다");
        }
        // 아직 아무 줄도 잠그지 않아서 카카오를 기다려도 다른 사람을 막지 않는다
        kakao.unlink(id);
        withdrawal.withdraw(id);
        jdbc.sql("""
                INSERT INTO change_logs (user_id, table_name, row_id, column_name, new_value)
                VALUES (?, 'users', ?, 'deleted_at', now()::text)
                """).params(currentUser.get().getId(), id).update();
    }

    private Target lock(int id) {
        return jdbc.sql("""
                SELECT role = 'ADMIN' AS admin, blocked_at IS NOT NULL AS blocked FROM users
                WHERE id = ? AND joined_at IS NOT NULL FOR UPDATE
                """).param(id).query(Target.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
