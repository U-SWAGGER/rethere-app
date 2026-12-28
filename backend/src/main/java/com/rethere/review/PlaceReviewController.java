package com.rethere.review;

import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import com.rethere.user.CurrentUser;
import com.rethere.user.User;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 장소의 리뷰. 로그인하지 않아도 본다. */
@RestController
class PlaceReviewController {

    static final int PAGE_SIZE = 10;

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final CurrentUser currentUser;

    PlaceReviewController(JdbcClient jdbc, PlaceRepository places, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.places = places;
        this.currentUser = currentUser;
    }

    /** answers는 현장 상태마다 고른 사람 수다. 아무도 고르지 않은 것은 없다. total은 리뷰 수, average는 별점의 평균이다. 리뷰가 없으면 null이다. */
    record Reviews(int total, BigDecimal average, Map<String, Integer> answers, List<Review> items) {
    }

    /** status와 tags의 값은 V22에 있다. "기타"에 적은 글은 관리자만 보므로 주지 않는다. works가 비어 있을 수 있다. edited는 쓴 뒤에 고쳤는지, mine은 내가 쓴 것인지다. photos는 사진 번호다. */
    record Review(int id, String nickname, LocalDate visitedOn, int rating, String status, List<String> works,
            List<String> tags, String content, boolean edited, boolean mine,
            List<Integer> photos) {
    }

    private record Total(int total, BigDecimal average) {
    }

    private record Count(String answer, int people) {
    }

    /** 최근에 방문한 것부터 10개씩 준다. 지운 리뷰는 보여주지도 세지도 않는다. */
    @GetMapping("/api/places/{id}/reviews")
    Reviews list(@PathVariable Integer id, @RequestParam(defaultValue = "1") int page) {
        if (page < 1 || page > 100_000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "없는 쪽이다");
        }
        Place place = places.findVisible(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        // 리뷰를 받은 뒤에 위치를 숨긴 곳이다. 글로 위치가 드러날 수 있다 (docs/11)
        if (!place.isLocationOpen()) {
            return new Reviews(0, null, Map.of(), List.of());
        }
        Total total = jdbc.sql("SELECT count(*) AS total, round(avg(rating), 1) AS average FROM reviews"
                + " WHERE place_id = ? AND deleted_at IS NULL").param(id).query(Total.class).single();
        Map<String, Integer> answers = jdbc.sql("""
                SELECT c.answer, count(DISTINCT r.user_id) AS people
                FROM reviews r JOIN status_checks c ON c.review_id = r.id
                WHERE r.place_id = ? AND r.deleted_at IS NULL GROUP BY c.answer
                """).param(id).query(Count.class).list().stream()
                .collect(Collectors.toMap(Count::answer, Count::people));
        // 쓴 뒤에 숨긴 촬영 사실의 작품은 뺀다
        List<Review> items = jdbc.sql("""
                SELECT r.id, u.nickname, r.visited_on, r.rating, c.answer, r.content, r.updated_at, r.user_id = ?::integer AS mine,
                       ARRAY(SELECT w.title FROM review_works rw JOIN works w ON w.id = rw.work_id
                             JOIN appearances a ON a.work_id = w.id AND a.place_id = r.place_id
                             WHERE rw.review_id = r.id AND a.visibility <> '숨김' ORDER BY w.id) AS works,
                       ARRAY(SELECT tag FROM review_tags t WHERE t.review_id = r.id ORDER BY tag) AS tags,
                       ARRAY(SELECT id FROM review_photos p WHERE p.review_id = r.id ORDER BY id) AS photos
                FROM reviews r JOIN users u ON u.id = r.user_id LEFT JOIN status_checks c ON c.review_id = r.id
                WHERE r.place_id = ? AND r.deleted_at IS NULL
                ORDER BY r.visited_on DESC, r.id DESC LIMIT ? OFFSET ?
                """).params(currentUser.find().map(User::getId).orElse(null), id, PAGE_SIZE, (page - 1) * PAGE_SIZE)
                .query((rs, n) -> new Review(rs.getInt("id"), rs.getString("nickname"),
                        rs.getObject("visited_on", LocalDate.class), rs.getInt("rating"), rs.getString("answer"),
                        texts(rs, "works"), texts(rs, "tags"), rs.getString("content"),
                        rs.getObject("updated_at") != null, rs.getBoolean("mine"),
                        numbers(rs, "photos")))
                .list();
        return new Reviews(total.total(), total.average(), answers, items);
    }

    static List<Integer> numbers(ResultSet rs, String column) throws SQLException {
        return List.of((Integer[]) rs.getArray(column).getArray());
    }

    static List<String> texts(ResultSet rs, String column) throws SQLException {
        return List.of((String[]) rs.getArray(column).getArray());
    }
}
