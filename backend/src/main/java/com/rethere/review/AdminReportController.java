package com.rethere.review;

import com.rethere.user.CurrentUser;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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

/**
 * 관리자가 리뷰 신고와 정보 고치기 요청을 보고 처리한다. 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다.
 * 보낸 사람은 관리자에게도 주지 않는다. 리뷰를 쓴 사람에게 알려질 길을 만들지 않는다.
 */
@RestController
@RequestMapping("/api/admin/reports")
class AdminReportController {

    private final JdbcClient jdbc;
    private final LastChecked lastChecked;
    private final CurrentUser currentUser;

    AdminReportController(JdbcClient jdbc, LastChecked lastChecked, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.lastChecked = lastChecked;
        this.currentUser = currentUser;
    }

    /**
     * @param reviewId 신고한 리뷰. 고치기 요청이면 null이고, userId부터 content까지도 null이다
     * @param reason 값은 V 파일의 reports에 있다
     * @param note 고치기 요청에 적은 글. 없으면 null이다
     * @param open 장소 화면이 열리는가. 숨겼거나, 위치를 공개하지 않는데 안내가 없으면 거짓이다
     * @param nickname 리뷰를 쓴 사람. userId는 그 사람의 번호이고 계정을 정지할 때 쓴다
     */
    record Report(int id, Integer reviewId, String reason, String note, Instant createdAt, int placeId, String placeName,
            boolean open, Integer userId, String nickname, LocalDate visitedOn, Integer rating, String content) {
    }

    private record Target(int placeId, boolean deleted) {
    }

    private record Ref(Integer reviewId) {
    }

    /** 대기 중인 것만, 먼저 들어온 것부터 준다. 쓴 사람이 스스로 지운 리뷰의 신고는 할 일이 없으므로 뺀다. */
    @GetMapping
    List<Report> list() {
        return jdbc.sql("""
                SELECT p.id AS place_id, p.name AS place_name, t.id, t.review_id, t.reason, t.note, t.created_at,
                       p.visibility <> '숨김' AND (p.location_visibility = 'EXACT' OR COALESCE(p.notice, '') <> '') AS open,
                       u.id AS user_id, u.nickname, r.visited_on, r.rating, r.content
                FROM reports t LEFT JOIN reviews r ON r.id = t.review_id LEFT JOIN users u ON u.id = r.user_id
                    JOIN places p ON p.id = COALESCE(t.place_id, r.place_id)
                WHERE t.status = 'WAITING' AND r.deleted_at IS NULL ORDER BY t.id
                """).query(Report.class).list();
    }

    /**
     * { "accept": false }면 그대로 두고 이 신고나 요청만 닫는다. 고치기 요청의 { "accept": true }는 장소 자료에서 고쳤다는 뜻이고,
     * 여기서 장소를 바꾸지는 않는다.
     *
     * <p>리뷰 신고의 { "accept": true, "notVisited": true나 false }는 리뷰를 지운다. 같은 리뷰의 다른 신고도 함께 끝난다.
     * notVisited가 참이면 가지 않고 쓴 것이므로 확인 기록도 빼고 마지막 확인일을 다시 계산한다 (docs/04 규칙 2).
     *
     * <p>잘못된 값은 400, 없는 번호는 404, 이미 처리했거나 그사이 지운 리뷰는 409다.
     */
    @PostMapping("/{id}/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void resolve(@PathVariable int id, @RequestBody Map<String, Object> body) {
        Integer reviewId = jdbc.sql("SELECT review_id FROM reports WHERE id = ?").param(id).query(Ref.class).optional()
                .orElseThrow(AdminReportController::notFound).reviewId();
        boolean accept = Boolean.TRUE.equals(body.get("accept"));
        // 확인 기록을 뺄지 빠뜨린 요청을 어느 한쪽으로 짐작하지 않는다
        Set<String> keys = accept && reviewId != null ? Set.of("accept", "notVisited") : Set.of("accept");
        if (!body.keySet().equals(keys) || !body.values().stream().allMatch(Boolean.class::isInstance)) {
            throw ReviewController.bad("처리 방법이 잘못됐다");
        }

        // 리뷰, 신고의 순서로 잠근다. 탈퇴와 완전히 지우기도 리뷰를 지우면서 신고를 지운다
        Target review = reviewId == null ? null : jdbc.sql(
                "SELECT place_id, deleted_at IS NOT NULL AS deleted FROM reviews WHERE id = ? FOR UPDATE")
                .param(reviewId).query(Target.class).optional().orElseThrow(AdminReportController::notFound);
        String status = jdbc.sql("SELECT status FROM reports WHERE id = ? FOR UPDATE").param(id).query(String.class)
                .optional().orElseThrow(AdminReportController::notFound);
        if (!status.equals("WAITING") || review != null && review.deleted()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "처리할 것이 없다");
        }
        if (accept && review != null) {
            deleteReview(reviewId, review.placeId(), body.get("notVisited").equals(true));
            return;
        }
        jdbc.sql("UPDATE reports SET status = ? WHERE id = ?").params(accept ? "ACCEPTED" : "REJECTED", id).update();
    }

    /** 쓴 사람이 지울 때처럼 바로 숨기고 30일 뒤에 완전히 지운다 (TrashCleaner). 쓴 사람에게 알리지 않는다 [결정]. */
    private void deleteReview(int reviewId, int placeId, boolean notVisited) {
        jdbc.sql("UPDATE reviews SET deleted_at = now() WHERE id = ?").param(reviewId).update();
        jdbc.sql("""
                INSERT INTO change_logs (user_id, table_name, row_id, column_name, new_value)
                VALUES (?, 'reviews', ?, 'deleted_at', now()::text)
                """).params(currentUser.get().getId(), reviewId).update();
        jdbc.sql("UPDATE reports SET status = 'ACCEPTED' WHERE review_id = ? AND status = 'WAITING'").param(reviewId)
                .update();
        if (notVisited) {
            jdbc.sql("DELETE FROM status_checks WHERE review_id = ?").param(reviewId).update();
            lastChecked.refresh(placeId);
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
