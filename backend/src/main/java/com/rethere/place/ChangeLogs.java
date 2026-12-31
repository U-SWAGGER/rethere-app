package com.rethere.place;

import com.rethere.place.application.usecase.ChangeLogCommandUseCase;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 다른 컨텍스트에서 관리자가 한 일을 남긴다. 장소를 고친 이력은 PlaceEdits가 남긴다. */
@Component
class ChangeLogs implements ChangeLogCommandUseCase {

    private final JdbcClient jdbc;

    ChangeLogs(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void recordReviewDeleted(int reviewId, int adminId) {
        jdbc.sql("""
                INSERT INTO change_logs (user_id, table_name, row_id, column_name, new_value)
                VALUES (?, 'reviews', ?, 'deleted_at', now()::text)
                """).params(adminId, reviewId).update();
    }
}
