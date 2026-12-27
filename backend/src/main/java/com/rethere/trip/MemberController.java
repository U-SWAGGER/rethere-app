package com.rethere.trip;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 여행의 일행. 참여한 일행만 본다. 보기 링크와 여행 기록의 응답에는 넣지 않는다. */
@RestController
@RequestMapping("/api/trips/{tripId}/members")
class MemberController {

    static final int NAME_MAX = 12;

    // 이름과 정산 조건은 정산(ExpenseController)과 같아야 한다. 다르면 MemberTest가 실패한다
    private static final String NAME = "COALESCE(u.nickname, p.name, '탈퇴한 일행')";

    private final JdbcClient jdbc;
    private final TripAccess access;
    private final TripLock lock;
    private final TripEvents events;

    MemberController(JdbcClient jdbc, TripAccess access, TripLock lock, TripEvents events) {
        this.jdbc = jdbc;
        this.access = access;
        this.lock = lock;
        this.events = events;
    }

    /**
     * @param id 일행 번호(trip_members). 사용자 번호가 아니다. 지출의 payerId로 보낸다
     * @param status NAME_ONLY, INVITED, JOINED, LEFT
     * @param inSettlement 지금 정산에 들어가는지. 참인 사람만 지출의 낸 사람이 될 수 있다. 초대만 받은 사람은 늘 거짓이다
     * @param owner 여행을 만든 사람인지
     * @param me 요청한 사람인지
     */
    record Member(Integer id, String name, String status, boolean inSettlement, boolean owner, boolean me) {
    }

    private record Target(String status, boolean owner) {
    }

    /** 초대만 받은 사람과 나간 사람, 정산에서 뺀 사람도 준다. 먼저 들어온 줄부터다. */
    @GetMapping
    List<Member> list(@PathVariable int tripId) {
        int me = access.requireMember(tripId);
        return jdbc.sql("""
                SELECT p.id, %s AS name, p.status, p.status <> 'INVITED' AND p.in_settlement AS in_settlement,
                       p.role = 'OWNER' AS owner, p.id = ? AS me
                FROM trip_members p LEFT JOIN users u ON u.id = p.user_id
                WHERE p.trip_id = ? ORDER BY p.id
                """.formatted(NAME)).params(me, tripId).query(Member.class).list();
    }

    /** 가입하지 않은 사람을 이름만 적는다. 일행이면 누구나 한다. 사용자가 없으므로 그 사람은 아무것도 볼 수 없다. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Member add(@PathVariable int tripId, @RequestBody Map<String, Object> body) {
        lock.requireMember(tripId);
        String name = clean(body.get("name"));
        // 정산에서 같은 이름이 둘이면 누구인지 알 수 없다. 목록에서 사라진 사람과는 겹쳐도 된다
        if (!jdbc.sql("""
                SELECT p.id FROM trip_members p LEFT JOIN users u ON u.id = p.user_id
                WHERE p.trip_id = ? AND %s = ? AND (p.in_settlement OR p.status IN ('JOINED', 'INVITED'))
                """.formatted(NAME)).params(tripId, name).query(Integer.class).list().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 이름의 일행이 있다");
        }
        int id = jdbc.sql("INSERT INTO trip_members (trip_id, name, status) VALUES (?, ?, 'NAME_ONLY') RETURNING id")
                .params(tripId, name).query(Integer.class).single();
        return new Member(id, name, "NAME_ONLY", true, false, false);
    }

    /**
     * 나가기(본인)와 내보내기(만든 사람). 바로 볼 수 없게 되고 줄은 남는다. 이미 나간 사람이면 아무것도 바꾸지 않는다.
     * 여행에 지출이 하나라도 있으면 정산에서는 계속 나눈다. 하나도 없으면 나눌 것이 없으므로 정산에서도 뺀다.
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void remove(@PathVariable int tripId, @PathVariable int id) {
        int me = lock.requireMember(tripId);
        if (id != me) {
            access.requireOwner(tripId);
        }
        Target target = lockMember(tripId, id);
        if (target.owner()) {
            throw bad("만든 사람은 나갈 수 없다. 여행을 지워야 한다");
        }
        if (target.status().equals("NAME_ONLY")) {
            throw bad("이름만 적은 사람은 정산에서 뺀다");
        }
        if (target.status().equals("LEFT")) {
            return;
        }
        jdbc.sql("""
                UPDATE trip_members SET status = 'LEFT', in_settlement = in_settlement AND status <> 'INVITED'
                    AND EXISTS (SELECT 1 FROM expenses WHERE trip_id = ?)
                WHERE id = ?
                """).params(tripId, id).update();
        // 열어 둔 일정의 연결을 끊는다
        events.changed(tripId);
        if (id != me) {
            // 내보낸 사람이 받아 둔 초대 링크로 다시 들어오지 못하게 한다
            jdbc.sql("UPDATE trips SET invite_key = NULL, invite_expires_at = NULL WHERE id = ?").param(tripId).update();
        }
    }

    /** 나간 사람과 이름만 적은 사람을 정산에서 뺀다. 만든 사람만 한다. 낸 지출이 있으면 409다. */
    @DeleteMapping("/{id}/settlement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void exclude(@PathVariable int tripId, @PathVariable int id) {
        lock.requireMember(tripId);
        access.requireOwner(tripId);
        Target target = lockMember(tripId, id);
        if (!List.of("LEFT", "NAME_ONLY").contains(target.status())) {
            throw bad("나간 사람과 이름만 적은 사람만 정산에서 뺀다");
        }
        // 일행의 줄을 잠근 다음 문장에서 본다. 한 문장으로 합치면 방금 저장된 지출을 놓친다
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM expenses WHERE payer_id = ?)").param(id).query(Boolean.class).single()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "낸 지출이 있다. 낸 사람을 먼저 고쳐야 한다");
        }
        jdbc.sql("UPDATE trip_members SET in_settlement = false WHERE id = ?").param(id).update();
    }

    private Target lockMember(int tripId, int id) {
        return jdbc.sql("""
                SELECT status, role = 'OWNER' AS owner FROM trip_members WHERE id = ? AND trip_id = ? FOR UPDATE
                """).params(id, tripId).query(Target.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** 앞뒤 공백을 뺀 이름. 보이는 글자가 없거나, 제어 문자나 이모지 반쪽이 있거나, 너무 길면 400이다. */
    private static String clean(Object input) {
        String name = input instanceof String text ? text.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "") : "";
        if (name.matches("[\\s\\p{Z}\\p{Cf}]*") || name.matches("(?s).*[\\p{Cc}\\p{Cs}].*") || name.length() > NAME_MAX) {
            throw bad("이름은 1자부터 12자까지다");
        }
        return name;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
