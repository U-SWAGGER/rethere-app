package com.rethere.review.infrastructure.persistence;

import com.rethere.review.application.port.ReviewReader;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 목록은 작품, 문구, 사진까지 한 문장으로 읽는다. JPA로 읽으면 리뷰마다 문장이 늘어난다. */
@Component
class ReviewReaderAdapter implements ReviewReader {

    private static final String ROWS = """
            SELECT r.id, r.user_id, r.place_id, r.visited_on, r.rating, c.answer, c.note, r.content, r.no_work,
                   ARRAY(SELECT work_id FROM review_works w WHERE w.review_id = r.id ORDER BY work_id) AS works,
                   ARRAY(SELECT tag FROM review_tags t WHERE t.review_id = r.id ORDER BY tag) AS tags,
                   r.updated_at IS NOT NULL AS edited,
                   ARRAY(SELECT id FROM review_photos p WHERE p.review_id = r.id ORDER BY id) AS photos
            FROM reviews r LEFT JOIN status_checks c ON c.review_id = r.id
            WHERE r.deleted_at IS NULL AND %s ORDER BY r.visited_on DESC, r.id DESC
            """;

    private final JdbcClient jdbc;

    ReviewReaderAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Count(String answer, int people) {
    }

    @Override
    public Summary summary(int placeId) {
        return jdbc.sql("SELECT count(*) AS total, round(avg(rating), 1) AS average FROM reviews"
                + " WHERE place_id = ? AND deleted_at IS NULL").param(placeId).query(Summary.class).single();
    }

    @Override
    public Map<String, Integer> answers(int placeId) {
        return jdbc.sql("""
                SELECT c.answer, count(DISTINCT r.user_id) AS people
                FROM reviews r JOIN status_checks c ON c.review_id = r.id
                WHERE r.place_id = ? AND r.deleted_at IS NULL GROUP BY c.answer
                """).param(placeId).query(Count.class).list().stream()
                .collect(Collectors.toMap(Count::answer, Count::people));
    }

    @Override
    public List<Row> ofPlace(int placeId, int limit, int offset) {
        return jdbc.sql(ROWS.formatted("r.place_id = ?") + " LIMIT ? OFFSET ?").params(placeId, limit, offset)
                .query((rs, n) -> row(rs)).list();
    }

    @Override
    public List<Row> ofUser(int userId) {
        return jdbc.sql(ROWS.formatted("r.user_id = ?")).param(userId).query((rs, n) -> row(rs)).list();
    }

    @Override
    public List<ReportRow> waitingReports() {
        return jdbc.sql("""
                SELECT t.id, t.review_id, t.reason, t.note, t.created_at, COALESCE(t.place_id, r.place_id) AS place_id,
                       r.user_id, r.visited_on, r.rating, r.content
                FROM reports t LEFT JOIN reviews r ON r.id = t.review_id
                WHERE t.status = 'WAITING' AND r.deleted_at IS NULL ORDER BY t.id
                """).query(ReportRow.class).list();
    }

    private static Row row(ResultSet rs) throws SQLException {
        return new Row(rs.getInt("id"), rs.getInt("user_id"), rs.getInt("place_id"),
                rs.getObject("visited_on", LocalDate.class), rs.getInt("rating"), rs.getString("answer"),
                rs.getString("note"), rs.getString("content"), rs.getBoolean("no_work"),
                List.of((Integer[]) rs.getArray("works").getArray()), List.of((String[]) rs.getArray("tags").getArray()),
                rs.getBoolean("edited"), List.of((Integer[]) rs.getArray("photos").getArray()));
    }
}
