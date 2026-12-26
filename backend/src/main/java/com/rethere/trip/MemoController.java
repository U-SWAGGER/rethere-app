package com.rethere.trip;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 함께 쓰는 메모. 참여한 일행이면 누가 적었든 더하고 고치고 지운다. 보기 링크와 여행 기록의 응답에는 넣지 않는다 (docs/02).
 *
 * <p>요청을 Map으로 받는다. record로 받으면 "true"와 1이 true로 바뀌어 저장되고, PATCH에서 뺀 값과 null을 구분할 수 없다.
 */
@RestController
@RequestMapping("/api/trips/{tripId}/memos")
class MemoController {

    static final int CONTENT_MAX = 60;

    /** %s는 trip_memos이거나, 같은 문장에서 방금 저장한 줄이다. */
    private static final String SELECT = """
            SELECT m.id, m.content, m.checked, COALESCE(u.nickname, '탈퇴한 일행') AS author_name
            FROM %s m JOIN trip_members p ON p.id = m.created_by LEFT JOIN users u ON u.id = p.user_id
            """;

    private final JdbcClient jdbc;
    private final TripAccess access;

    MemoController(JdbcClient jdbc, TripAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    /** authorName은 적은 사람이다. 다른 사람이 고쳐도 바뀌지 않는다. */
    record Memo(Integer id, String content, boolean checked, String authorName) {
    }

    /** 먼저 적은 것부터 준다. */
    @GetMapping
    List<Memo> list(@PathVariable int tripId) {
        access.requireMember(tripId);
        return jdbc.sql(SELECT.formatted("trip_memos") + "WHERE m.trip_id = ? ORDER BY m.id").param(tripId)
                .query(Memo.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Memo create(@PathVariable int tripId, @RequestBody Map<String, Object> body) {
        int me = lockTrip(tripId);
        return jdbc.sql("""
                WITH saved AS (
                    INSERT INTO trip_memos (trip_id, content, created_by, updated_by) VALUES (?, ?, ?, ?) RETURNING *)
                """ + SELECT.formatted("saved")).params(tripId, clean(body.get("content")), me, me)
                .query(Memo.class).single();
    }

    /** 보낸 값만 바꾼다. 한 사람이 체크하고 다른 사람이 글을 고쳐도 둘 다 남는다. 두 값 모두 null로 비울 수 없다. */
    @PatchMapping("/{id}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Memo update(@PathVariable int tripId, @PathVariable int id, @RequestBody Map<String, Object> body) {
        int me = lockTrip(tripId);
        if (!body.containsKey("content") && !body.containsKey("checked")) {
            throw bad("고칠 값이 없다");
        }
        String content = body.containsKey("content") ? clean(body.get("content")) : null;
        Object checked = body.get("checked");
        if (body.containsKey("checked") && !(checked instanceof Boolean)) {
            throw bad("체크는 true나 false다");
        }
        return jdbc.sql("""
                WITH saved AS (
                    UPDATE trip_memos SET content = COALESCE(?, content), checked = COALESCE(?, checked),
                        updated_by = ?, updated_at = now()
                    WHERE id = ? AND trip_id = ? RETURNING *)
                """ + SELECT.formatted("saved")).params(content, checked, me, id, tripId)
                .query(Memo.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void remove(@PathVariable int tripId, @PathVariable int id) {
        lockTrip(tripId);
        if (jdbc.sql("DELETE FROM trip_memos WHERE id = ? AND trip_id = ?").params(id, tripId).update() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    /**
     * 여행의 줄을 메모와 일행의 줄보다 먼저 잠그고, 잠근 다음 문장에서 권한을 다시 본다. 지출을 저장할 때와 같은 순서다.
     * 메모가 여행과 일행을 가리켜서 저장할 때 그 줄도 잠긴다. 여행부터 잠그지 않으면 일행을 잇는 것과 서로 기다리다 멈추고(데드락),
     * 기다리는 사이에 내보낸 사람의 메모가 저장된다. 같은 트랜잭션에서 부른다.
     *
     * @return 나의 일행 번호
     */
    private int lockTrip(int tripId) {
        // 일행이 아닌 사람이 남의 여행을 잠그지 못하게 먼저 본다
        access.requireMember(tripId);
        jdbc.sql("SELECT id FROM trips WHERE id = ? FOR NO KEY UPDATE").param(tripId).query(Integer.class).optional();
        return access.requireMember(tripId);
    }

    /** 앞뒤 공백을 뺀 한 줄. 글자가 아니거나, 보이는 글자가 없거나, 제어 문자나 DB에 넣을 수 없는 이모지 반쪽이 있거나, 너무 길면 400이다. */
    private static String clean(Object input) {
        String content = input instanceof String text ? text.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "") : "";
        if (content.matches("[\\s\\p{Z}\\p{Cf}]*") || content.matches("(?s).*[\\p{Cc}\\p{Cs}].*")
                || content.length() > CONTENT_MAX) {
            throw bad("메모는 한 줄에 1자부터 60자까지다");
        }
        return content;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
