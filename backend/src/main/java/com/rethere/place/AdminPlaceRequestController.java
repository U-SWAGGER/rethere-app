package com.rethere.place;

import com.rethere.notification.NotificationSender;
import com.rethere.notification.NotificationType;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 관리자가 찾기 요청을 보고 처리한다. 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다. 보낸 사람은 주지 않는다. */
@RestController
@RequestMapping("/api/admin/requests")
class AdminPlaceRequestController {

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final NotificationSender notifications;

    AdminPlaceRequestController(JdbcClient jdbc, PlaceRepository places, NotificationSender notifications) {
        this.jdbc = jdbc;
        this.places = places;
        this.notifications = notifications;
    }

    record AdminRequest(int id, String workTitle, String episode, String scene, String link, String status, int waiting,
            Instant createdAt) {
    }

    record Done(Integer placeId) {
    }

    record Close(String reason) {
    }

    record Merge(Integer into) {
    }

    /** 끝나지 않은 것만, 기다리는 사람이 많은 것부터 준다. */
    @GetMapping
    List<AdminRequest> list() {
        return jdbc.sql("""
                SELECT r.id, r.work_title, r.episode, r.scene, r.link, r.status, r.created_at,
                       (SELECT count(*) FROM place_request_waiters w WHERE w.request_id = r.id) AS waiting
                FROM place_requests r WHERE r.status IN ('WAITING', 'SEARCHING') ORDER BY waiting DESC, r.id
                """).query(AdminRequest.class).list();
    }

    /** 찾기 시작한다. 이때부터 다른 회원에게 작품과 장면이 보인다. */
    @PostMapping("/{id}/search")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void search(@PathVariable int id) {
        lockOpen(id);
        jdbc.sql("UPDATE place_requests SET status = 'SEARCHING' WHERE id = ?").param(id).update();
    }

    /** 찾아서 올렸다. 장소는 이미 있어야 하고, 화면에 나오지 않는 장소면 400이다. 기다리던 사람 모두에게 알린다. */
    @PostMapping("/{id}/done")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void done(@PathVariable int id, @RequestBody Done body) {
        if (body.placeId() == null || places.findVisible(body.placeId()).isEmpty()) {
            throw bad("화면에 나오는 장소를 고른다");
        }
        lockOpen(id);
        jdbc.sql("UPDATE place_requests SET status = 'DONE', place_id = ? WHERE id = ?").params(body.placeId(), id)
                .update();
        tell(id, NotificationType.REQUEST_DONE, body.placeId());
    }

    /** 올리지 않고 닫는다. reason은 NOT_FOUND(찾지 못함)나 HOME(누군가 사는 집)이다. 기다리던 사람 모두에게 알린다. */
    @PostMapping("/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void close(@PathVariable int id, @RequestBody Close body) {
        if (body.reason() == null || !Set.of("NOT_FOUND", "HOME").contains(body.reason())) {
            throw bad("닫는 까닭을 고른다");
        }
        lockOpen(id);
        jdbc.sql("UPDATE place_requests SET status = 'CLOSED', close_reason = ? WHERE id = ?").params(body.reason(), id)
                .update();
        tell(id, NotificationType.REQUEST_CLOSED, id);
    }

    /** 말만 다른 같은 요청을 into로 합친다. 기다리는 사람을 옮기고 이 요청은 지운다. 둘 다 기다리던 사람은 한 번만 센다. */
    @PostMapping("/{id}/merge")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void merge(@PathVariable int id, @RequestBody Merge body) {
        if (body.into() == null || body.into() == id) {
            throw bad("합칠 다른 요청을 고른다");
        }
        // 두 관리자가 서로 거꾸로 합쳐도 멈추지 않게 번호 순서로 잠근다
        lockOpen(Math.min(id, body.into()));
        lockOpen(Math.max(id, body.into()));
        jdbc.sql("""
                INSERT INTO place_request_waiters (request_id, user_id, sent, created_at)
                SELECT ?, user_id, sent, created_at FROM place_request_waiters WHERE request_id = ? ON CONFLICT DO NOTHING
                """).params(body.into(), id).update();
        jdbc.sql("DELETE FROM place_requests WHERE id = ?").param(id).update();
    }

    /** 없는 번호는 404, 이미 끝난 요청은 409다. */
    private void lockOpen(int id) {
        String status = jdbc.sql("SELECT status FROM place_requests WHERE id = ? FOR UPDATE").param(id)
                .query(String.class).optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!Set.of("WAITING", "SEARCHING").contains(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 끝난 요청이다");
        }
    }

    private void tell(int id, NotificationType type, int target) {
        Instant now = Instant.now();
        jdbc.sql("SELECT user_id FROM place_request_waiters WHERE request_id = ? ORDER BY user_id").param(id)
                .query(Integer.class).list().forEach(user -> notifications.schedule(user, type, target, now));
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
