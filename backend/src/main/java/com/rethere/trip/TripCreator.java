package com.rethere.trip;

import com.rethere.user.CurrentUser;
import java.time.LocalDate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 지금 요청을 보낸 사람의 여행을 만든다. 새로 만들 때와 담아올 때 함께 쓴다. */
@Component
class TripCreator {

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    TripCreator(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /** 값은 부르는 쪽이 먼저 확인한다. sourceId는 담아온 여행의 원본이고, 새로 만들면 null이다. */
    int create(String title, LocalDate startDate, int days, Integer sourceId) {
        // 여행과 만든 사람을 한 번에 넣는다. 하나만 남는 일이 없다
        return jdbc.sql("""
                WITH created AS (INSERT INTO trips (title, start_date, days, source_trip_id)
                                 VALUES (:title, :start, :days, :source::int) RETURNING id)
                INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)
                SELECT id, :me, 'OWNER', 'JOINED', now(), gen_random_uuid() FROM created RETURNING trip_id
                """).param("title", title).param("start", startDate).param("days", days).param("source", sourceId)
                .param("me", currentUser.get().getId()).query(Integer.class).single();
    }
}
