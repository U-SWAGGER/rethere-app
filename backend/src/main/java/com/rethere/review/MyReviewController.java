package com.rethere.review;

import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import com.rethere.user.CurrentUser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 내가 쓴 리뷰. 내 기록의 "다녀온 곳"에 쓴다. */
@RestController
class MyReviewController {

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final CurrentUser currentUser;

    MyReviewController(JdbcClient jdbc, PlaceRepository places, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.places = places;
        this.currentUser = currentUser;
    }

    /**
     * place가 null이면 나중에 숨긴 곳, "볼 수 없는 장소"다. 이때는 works도 비어 있다. 내가 적은 글과 고른 것은 그대로 준다.
     * status의 값은 V22에 있다. works가 비어 있어도 noWork가 거짓이면 작품을 숨긴 것이다.
     * edited는 쓴 뒤에 고쳤는지다. photos는 사진 번호이고, 사진을 보여줄 수 없는 장소면 비어 있다.
     */
    record MyReview(Integer id, LocalDate visitedOn, int rating, String status, String statusNote, String content,
            boolean noWork, List<String> tags, boolean edited, MyPlace place, List<Work> works,
            List<Integer> photos) {
    }

    /** 위치를 공개하지 않으면 좌표가 null이다. */
    record MyPlace(Integer placeId, String name, Place.VisitState visitState, String access, BigDecimal latitude,
            BigDecimal longitude) {
    }

    record Work(Integer id, String title) {
    }

    private record Row(Integer id, Integer placeId, LocalDate visitedOn, int rating, String status, String statusNote,
            String content, boolean noWork, List<String> tags, boolean edited, List<Integer> photos) {
    }

    private record Seen(Integer reviewId, Integer id, String title) {
    }

    /** 최근에 방문한 것부터 모두 준다. 화면이 달마다 묶고 작품으로 거른다. */
    @GetMapping("/api/me/reviews")
    List<MyReview> list() {
        int me = currentUser.get().getId();
        List<Row> rows = jdbc.sql("""
                SELECT r.id, r.place_id, r.visited_on, r.rating, c.answer AS status, c.note AS status_note, r.content, r.no_work,
                       ARRAY(SELECT tag FROM review_tags t WHERE t.review_id = r.id ORDER BY tag) AS tags,
                       r.updated_at IS NOT NULL AS edited,
                       ARRAY(SELECT id FROM review_photos p WHERE p.review_id = r.id ORDER BY id) AS photos
                FROM reviews r LEFT JOIN status_checks c ON c.review_id = r.id
                WHERE r.user_id = ? AND r.deleted_at IS NULL ORDER BY r.visited_on DESC, r.id DESC
                """).param(me).query((rs, n) -> new Row(rs.getInt("id"), rs.getInt("place_id"),
                        rs.getObject("visited_on", LocalDate.class), rs.getInt("rating"), rs.getString("status"),
                        rs.getString("status_note"), rs.getString("content"), rs.getBoolean("no_work"),
                        PlaceReviewController.texts(rs, "tags"), rs.getBoolean("edited"),
                        PlaceReviewController.numbers(rs, "photos")))
                .list();
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Integer, Place> visible = places.findAllVisible(rows.stream().map(Row::placeId).distinct().toList())
                .stream().collect(Collectors.toMap(Place::getId, Function.identity()));
        // 쓴 뒤에 숨긴 촬영 사실의 작품은 뺀다
        Map<Integer, List<Seen>> works = jdbc.sql("""
                SELECT r.id AS review_id, w.id, w.title
                FROM reviews r JOIN review_works rw ON rw.review_id = r.id JOIN works w ON w.id = rw.work_id
                JOIN appearances a ON a.work_id = w.id AND a.place_id = r.place_id AND a.visibility <> '숨김'
                WHERE r.user_id = ? AND r.deleted_at IS NULL ORDER BY w.id
                """).param(me).query(Seen.class).list().stream().collect(Collectors.groupingBy(Seen::reviewId));
        return rows.stream().map(r -> {
            Place p = visible.get(r.placeId());
            return new MyReview(r.id(), r.visitedOn(), r.rating(), r.status(), r.statusNote(), r.content(), r.noWork(),
                    r.tags(), r.edited(),
                    p == null ? null : new MyPlace(p.getId(), p.getName(), p.getVisitState(), p.getAccess(),
                            p.getLatitude(), p.getLongitude()),
                    p == null ? List.of() : works.getOrDefault(r.id(), List.of()).stream()
                            .map(w -> new Work(w.id(), w.title())).toList(),
                    p == null || !p.isLocationOpen() ? List.of() : r.photos());
        }).toList();
    }
}
