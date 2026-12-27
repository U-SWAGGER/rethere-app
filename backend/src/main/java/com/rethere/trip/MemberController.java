package com.rethere.trip;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 여행의 일행. 참여한 일행만 본다. 보기 링크와 여행 기록의 응답에는 넣지 않는다. */
@RestController
@RequestMapping("/api/trips/{tripId}/members")
class MemberController {

    private final JdbcClient jdbc;
    private final TripAccess access;

    MemberController(JdbcClient jdbc, TripAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    /**
     * @param id 일행 번호(trip_members). 사용자 번호가 아니다. 지출의 payerId로 보낸다
     * @param status NAME_ONLY, INVITED, JOINED, LEFT
     * @param inSettlement 지금 정산에 들어가는지. 참인 사람만 지출의 낸 사람이 될 수 있다. 초대만 받은 사람은 늘 거짓이다
     */
    record Member(Integer id, String name, String status, boolean inSettlement) {
    }

    /** 초대만 받은 사람과 나간 사람도 준다. 먼저 들어온 줄부터다. */
    @GetMapping
    List<Member> list(@PathVariable int tripId) {
        access.requireMember(tripId);
        // 이름과 정산 조건은 정산(ExpenseController)과 같아야 한다. 다르면 MemberTest가 실패한다
        return jdbc.sql("""
                SELECT p.id, COALESCE(u.nickname, p.name, '탈퇴한 일행') AS name, p.status,
                       p.status <> 'INVITED' AND p.in_settlement AS in_settlement
                FROM trip_members p LEFT JOIN users u ON u.id = p.user_id
                WHERE p.trip_id = ? ORDER BY p.id
                """).param(tripId).query(Member.class).list();
    }
}
