package com.rethere.review;

import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import com.rethere.user.CurrentUser;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 리뷰 신고와 장소의 정보 고치기 요청. 적어 두기만 하고 리뷰나 장소는 바꾸지 않는다. 관리자가 보고 처리한다 (#56). */
@RestController
class ReportController {

    /** 한 사람이 24시간 동안 보낼 수 있는 수. 신고와 요청을 함께 센다. */
    static final int DAILY_MAX = 10;
    static final int NOTE_MAX = 200;

    private static final Set<String> REVIEW_REASONS = Set.of("NOT_VISITED", "FACE", "AD", "OTHER");
    private static final Set<String> PLACE_REASONS =
            Set.of("GONE", "NO_ENTRY", "WRONG_LOCATION", "WRONG_CLOSED_DAYS", "WRONG_WORK");

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final CurrentUser currentUser;

    ReportController(JdbcClient jdbc, PlaceRepository places, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.places = places;
        this.currentUser = currentUser;
    }

    private record Target(int userId, int placeId) {
    }

    /**
     * 리뷰 신고는 { "reviewId", "reason" }, 고치기 요청은 { "placeId", "reason", "note" }다. note는 빼도 된다.
     * 이미 신고한 리뷰를 또 신고해도 204이고 한 건 그대로다.
     *
     * <p>잘못된 값이나 내가 쓴 리뷰는 400, 볼 수 없는 리뷰나 장소는 404, 위치를 공개하지 않는 장소의 고치기 요청은 409,
     * 하루에 보낼 수 있는 수를 넘으면 429다.
     */
    @PostMapping("/api/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void report(@RequestBody Map<String, Object> body) {
        boolean forReview = body.containsKey("reviewId");
        if (forReview == body.containsKey("placeId")) {
            throw ReviewController.bad("리뷰나 장소 가운데 하나만 보낸다");
        }
        if (!(body.get("reason") instanceof String reason)
                || !(forReview ? REVIEW_REASONS : PLACE_REASONS).contains(reason)) {
            throw ReviewController.bad("이유를 하나 고른다");
        }
        String note = ReviewController.text(body.get("note"), NOTE_MAX, true, "글은 200자까지다");
        if (forReview && note != null) {
            throw ReviewController.bad("리뷰 신고에는 글을 적지 않는다");
        }
        int me = currentUser.get().getId();
        if (forReview) {
            reportReview(me, ReviewController.number(body.get("reviewId"), "리뷰를 고른다"), reason);
        } else {
            requestFix(me, ReviewController.number(body.get("placeId"), "장소를 고른다"), reason, note);
        }
    }

    private void reportReview(int me, int reviewId, String reason) {
        Target review = jdbc.sql("SELECT user_id, place_id FROM reviews WHERE id = ? AND deleted_at IS NULL")
                .param(reviewId).query(Target.class).optional().orElseThrow(ReportController::notFound);
        // 장소 화면에 나오지 않는 리뷰는 없는 것과 같다
        places.findVisible(review.placeId()).filter(Place::isLocationOpen).orElseThrow(ReportController::notFound);
        if (review.userId() == me) {
            throw ReviewController.bad("내가 쓴 리뷰다");
        }
        lock(me);
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM reports WHERE review_id = ? AND user_id = ?)")
                .params(reviewId, me).query(Boolean.class).single()) {
            return;
        }
        requireRoom(me);
        jdbc.sql("INSERT INTO reports (user_id, review_id, reason) VALUES (?, ?, ?)").params(me, reviewId, reason).update();
    }

    private void requestFix(int me, int placeId, String reason, String note) {
        Place place = places.findVisible(placeId).orElseThrow(ReportController::notFound);
        // 리뷰와 같다. 글로 정확한 위치가 들어올 수 있다 (docs/11)
        if (!place.isLocationOpen()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "고치기 요청을 받지 않는 장소다");
        }
        lock(me);
        requireRoom(me);
        jdbc.sql("INSERT INTO reports (user_id, place_id, reason, note) VALUES (?, ?, ?, ?)")
                .params(me, placeId, reason, note).update();
    }

    /** 한 사람이 한꺼번에 여러 번 보내도 차례로 센다. 세는 것은 다음 문장에서 한다. */
    private void lock(int me) {
        jdbc.sql("SELECT id FROM users WHERE id = ? FOR NO KEY UPDATE").param(me).query(Integer.class).optional();
    }

    private void requireRoom(int me) {
        int sent = jdbc.sql("SELECT count(*) FROM reports WHERE user_id = ? AND created_at > now() - interval '24 hours'")
                .param(me).query(Integer.class).single();
        if (sent >= DAILY_MAX) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "하루에 보낼 수 있는 수를 넘었다");
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
