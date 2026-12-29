package com.rethere.place;

import com.rethere.user.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 촬영지 찾기 요청. 가입한 사람만 부른다 (SecurityConfig). 사진은 받지 않는다. */
@RestController
class PlaceRequestController {

    /** 한 사람이 24시간에 보낼 수 있는 요청의 수 [제안]. "저도 기다려요"는 세지 않는다. */
    static final int DAILY_MAX = 10;
    private static final int LIST_MAX = 100;

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    PlaceRequestController(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /** waiting은 기다리는 사람 수, mine은 나도 기다리는지다. */
    record OpenRequest(int id, String workTitle, String episode, String scene, int waiting, boolean mine) {
    }

    /**
     * @param status WAITING, SEARCHING, DONE, CLOSED
     * @param closeReason CLOSED일 때만 있다. NOT_FOUND나 HOME
     * @param placeId DONE일 때 올린 장소. 그 뒤에 숨겼으면 null이다
     * @param requestedAt 내가 요청하거나 기다리기 시작한 때
     */
    record MyRequest(int id, String workTitle, String episode, String scene, String status, String closeReason,
            Integer placeId, Instant requestedAt) {
    }

    /** 찾는 중인 요청. 기다리는 사람이 많은 순서다. 관리자가 아직 보지 않은 글과 참고 링크는 주지 않는다. */
    @GetMapping("/api/requests")
    List<OpenRequest> list() {
        return jdbc.sql("""
                SELECT r.id, r.work_title, r.episode, r.scene, count(w.user_id) AS waiting,
                       COALESCE(bool_or(w.user_id = ?), false) AS mine
                FROM place_requests r LEFT JOIN place_request_waiters w ON w.request_id = r.id
                WHERE r.status = 'SEARCHING' GROUP BY r.id ORDER BY waiting DESC, r.id LIMIT ?
                """).params(currentUser.get().getId(), LIST_MAX).query(OpenRequest.class).list();
    }

    @GetMapping("/api/me/requests")
    List<MyRequest> mine() {
        return jdbc.sql("""
                SELECT r.id, r.work_title, r.episode, r.scene, r.status, r.close_reason, p.id AS place_id,
                       w.created_at AS requested_at
                FROM place_request_waiters w JOIN place_requests r ON r.id = w.request_id
                    LEFT JOIN places p ON p.id = r.place_id AND p.visibility <> '숨김'
                        AND (p.location_visibility = 'EXACT' OR COALESCE(p.notice, '') <> '')
                WHERE w.user_id = ? ORDER BY w.created_at DESC, r.id DESC
                """).param(currentUser.get().getId()).query(MyRequest.class).list();
    }

    /**
     * { "workTitle", "episode", "scene", "link" }. episode와 link는 빼도 된다. 아직 끝나지 않은 똑같은 요청이 있으면
     * 새로 만들지 않고 함께 기다린다. 잘못된 값은 400, 하루에 보낼 수 있는 수를 넘으면 429다.
     */
    @PostMapping("/api/requests")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void request(@RequestBody Map<String, Object> body) {
        String title = AdminPlaceController.clean(body.get("workTitle"), 100);
        String episode = AdminPlaceController.clean(body.get("episode"), 20);
        String scene = AdminPlaceController.clean(body.get("scene"), 100);
        String link = AdminPlaceController.clean(body.get("link"), 500);
        if (title == null || scene == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "작품 이름과 장면을 적는다");
        }
        if (link != null && !link.matches("(?i)https?://\\S+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "링크는 웹 주소만 받는다");
        }
        int me = currentUser.get().getId();
        lock(me);
        // 두 사람이 함께 보내도 하나만 생긴다. 앞사람이 링크를 적지 않았으면 뒷사람의 것을 쓴다
        int id = jdbc.sql("""
                INSERT INTO place_requests AS r (work_title, episode, scene, link, same_key) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (same_key) WHERE status IN ('WAITING', 'SEARCHING')
                DO UPDATE SET link = COALESCE(r.link, EXCLUDED.link) RETURNING id
                """).params(title, episode, scene, link, PlaceText.squash(title) + "\n"
                        + (episode == null ? "" : PlaceText.squash(episode)) + "\n" + PlaceText.squash(scene))
                .query(Integer.class).single();
        int added = addWaiter(id, me, true);
        int sent = jdbc.sql("SELECT count(*) FROM place_request_waiters WHERE user_id = ? AND sent"
                + " AND created_at > now() - interval '24 hours'").param(me).query(Integer.class).single();
        // 넘으면 위에서 넣은 것까지 모두 되돌아간다
        if (added > 0 && sent > DAILY_MAX) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "하루에 보낼 수 있는 수를 넘었다");
        }
    }

    /** 저도 기다려요. 이미 기다리면 그대로 204다. 찾는 중이 아닌 요청은 없는 번호와 똑같이 404다. */
    @PostMapping("/api/requests/{id}/wait")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void waitFor(@PathVariable int id) {
        int me = currentUser.get().getId();
        lock(me);
        jdbc.sql("SELECT id FROM place_requests WHERE id = ? AND status = 'SEARCHING' FOR UPDATE").param(id)
                .query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        addWaiter(id, me, false);
    }

    /** 한 사람이 한꺼번에 여러 번 보내도 차례로 센다. */
    private void lock(int me) {
        jdbc.sql("SELECT id FROM users WHERE id = ? FOR NO KEY UPDATE").param(me).query(Integer.class).optional();
    }

    private int addWaiter(int id, int me, boolean sent) {
        return jdbc.sql("INSERT INTO place_request_waiters (request_id, user_id, sent) VALUES (?, ?, ?)"
                + " ON CONFLICT DO NOTHING").params(id, me, sent).update();
    }
}
