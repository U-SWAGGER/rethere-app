package com.rethere.trip;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 가입한 사람을 일행에 넣는다. 초대 수락과 편집 요청 승인이 함께 쓴다. */
@Component
class TripJoin {

    private final JdbcClient jdbc;

    TripJoin(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 여행의 줄을 잠근 뒤에 부른다. 이미 일행이면 아무것도 바꾸지 않는다. 나갔던 사람은 있던 줄로 돌아와서 적어 둔 지출과 메모가 이어진다.
     * 참여한 일행은 모두 똑같이 나누므로, 정산에서 빠졌던 사람도 다시 들어간다. 기다리던 편집 요청은 끝나고 횟수는 0이 된다.
     *
     * @return 새로 들어왔는가
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean join(int tripId, int userId) {
        int joined = jdbc.sql("""
                INSERT INTO trip_members (trip_id, user_id, status, joined_at, record_key)
                VALUES (?, ?, 'JOINED', now(), gen_random_uuid())
                ON CONFLICT (trip_id, user_id) DO UPDATE SET status = 'JOINED', joined_at = now(), left_at = NULL, reinvited_until = NULL,
                    in_settlement = true
                WHERE trip_members.status <> 'JOINED'
                """).params(tripId, userId).update();
        jdbc.sql("UPDATE trip_edit_requests SET status = 'APPROVED', retries = 0 WHERE trip_id = ? AND user_id = ?")
                .params(tripId, userId).update();
        return joined > 0;
    }

    /** 여행을 만든 사람의 사용자 번호. */
    int owner(int tripId) {
        return jdbc.sql("SELECT user_id FROM trip_members WHERE trip_id = ? AND role = 'OWNER'").param(tripId)
                .query(Integer.class).single();
    }
}
