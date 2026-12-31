package com.rethere.place;

import com.rethere.review.application.usecase.StatusCheckQueryUseCase;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 장소의 마지막 확인일. 확인 기록을 더하거나 고치거나 빼면 이것으로만 다시 계산한다. 다른 곳에서 값을 적지 않는다. */
@Component
public class LastChecked {

    private final JdbcClient jdbc;
    private final StatusCheckQueryUseCase checks;

    LastChecked(JdbcClient jdbc, StatusCheckQueryUseCase checks) {
        this.jdbc = jdbc;
        this.checks = checks;
    }

    /** 반영한 확인 기록 가운데 가장 최근의 방문 날짜다. 하나도 없으면 비운다 (docs/04 규칙 1). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void refresh(int placeId) {
        jdbc.sql("""
                INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '모름', '모름', '모름')
                ON CONFLICT DO NOTHING
                """).param(placeId).update();
        // 두 사람이 함께 쓰면 서로의 기록을 못 본다. 줄을 먼저 잠그고 그다음 문장에서 날짜를 묻는다
        jdbc.sql("SELECT place_id FROM place_status WHERE place_id = ? FOR UPDATE").param(placeId)
                .query(Integer.class).single();
        jdbc.sql("UPDATE place_status SET last_checked_on = ? WHERE place_id = ?")
                .params(checks.lastAppliedOn(placeId).orElse(null), placeId).update();
    }
}
