package com.rethere.settlement;

import com.rethere.trip.TripAccess;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 지출. 참여한 일행이면 누가 적었든 더하고 고치고 지운다. 요청과 응답의 모양은 docs/18에 있다.
 *
 * <p>요청을 Map으로 받는다. record로 받으면 1.5가 1로, "100"이 100으로 바뀌어 저장되고, PATCH에서 뺀 값과 null을 구분할 수 없다.
 */
@RestController
@RequestMapping("/api/trips/{tripId}/expenses")
class ExpenseController {

    static final int NAME_MAX = 30;
    static final int MEMO_MAX = 60;
    /** 화면의 금액 칸이 받는 아홉 자리까지다. */
    static final int AMOUNT_MAX = 999_999_999;

    private static final Set<String> FIELDS = Set.of("name", "amount", "payerId", "spentOn", "memo");

    /** 정산에 넣는 일행. p는 trip_members다. 낸 사람과 정산 인원의 조건이 다르면 계산할 수 없어서 함께 쓴다 (docs/18) */
    static final String IN_SETTLEMENT = "p.status <> 'INVITED' AND p.in_settlement";
    /** 일행의 이름. p는 trip_members, u는 users다. */
    static final String MEMBER_NAME = "COALESCE(u.nickname, p.name, '탈퇴한 일행')";

    private static final String SELECT = """
            SELECT e.id, e.name, e.amount, e.payer_id, e.spent_on, e.memo,
                   CASE WHEN p.id IS NOT NULL THEN %s END AS payer_name
            FROM expenses e
            LEFT JOIN trip_members p ON p.id = e.payer_id
            LEFT JOIN users u ON u.id = p.user_id
            """.formatted(MEMBER_NAME);

    private final JdbcClient jdbc;
    private final TripAccess access;

    ExpenseController(JdbcClient jdbc, TripAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    /** payerId는 일행 번호(trip_members)다. 낸 사람, 날짜, 메모는 적지 않았으면 null이다. */
    record Expense(Integer id, String name, int amount, Integer payerId, String payerName, LocalDate spentOn,
            String memo) {
    }

    record Expenses(long total, List<Expense> items) {
    }

    private record Input(String name, int amount, Integer payerId, LocalDate spentOn, String memo) {
    }

    /** 나중에 적은 것부터 준다. */
    @GetMapping
    Expenses list(@PathVariable int tripId) {
        access.requireMember(tripId);
        List<Expense> items = jdbc.sql(SELECT + "WHERE e.trip_id = ? ORDER BY e.id DESC").param(tripId)
                .query(Expense.class).list();
        return new Expenses(items.stream().mapToLong(Expense::amount).sum(), items);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Expense create(@PathVariable int tripId, @RequestBody Map<String, Object> body) {
        int me = lockTrip(tripId);
        Input input = read(body);
        checkPayer(tripId, input.payerId());
        int id = jdbc.sql("""
                INSERT INTO expenses (trip_id, name, amount, payer_id, spent_on, memo, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                """).params(tripId, input.name(), input.amount(), input.payerId(), input.spentOn(), input.memo(), me)
                .query(Integer.class).single();
        return find(id);
    }

    /** 보낸 값만 고친다. 낸 사람, 날짜, 메모는 null을 보내면 비운다. */
    @PatchMapping("/{id}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Expense update(@PathVariable int tripId, @PathVariable int id, @RequestBody Map<String, Object> body) {
        lockTrip(tripId);
        if (Collections.disjoint(body.keySet(), FIELDS)) {
            throw bad("고칠 값이 없다");
        }
        // 줄을 잠가서, 두 사람이 서로 다른 값을 함께 고쳐도 둘 다 남는다
        var merged = new HashMap<>(jdbc.sql("""
                SELECT name, amount, payer_id AS "payerId", spent_on::text AS "spentOn", memo
                FROM expenses WHERE id = ? AND trip_id = ? FOR UPDATE
                """).params(id, tripId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        merged.putAll(body);
        Input input = read(merged);
        if (body.containsKey("payerId")) {
            checkPayer(tripId, input.payerId());
        }
        jdbc.sql("""
                UPDATE expenses SET name = ?, amount = ?, payer_id = ?, spent_on = ?, memo = ?, updated_at = now()
                WHERE id = ?
                """).params(input.name(), input.amount(), input.payerId(), input.spentOn(), input.memo(), id).update();
        return find(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void remove(@PathVariable int tripId, @PathVariable int id) {
        lockTrip(tripId);
        if (jdbc.sql("DELETE FROM expenses WHERE id = ? AND trip_id = ?").params(id, tripId).update() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    /**
     * 여행의 줄을 다른 줄보다 먼저 잠근다. 지출과 일행을 함께 고치는 기능과 순서가 같아야 서로 기다리다 멈추지 않는다 (docs/18).
     * 기다리는 사이에 나갔거나 여행이 지워졌을 수 있어서, 잠근 다음 문장에서 권한을 다시 본다.
     * 한 문장으로 합치거나 REPEATABLE_READ로 열면 기다리기 전의 권한이 보인다.
     * 잠그기 전에도 보는 것은 일행이 아닌 사람이 남의 여행을 잠그지 못하게 하려는 것이다.
     *
     * @return 나의 일행 번호
     */
    private int lockTrip(int tripId) {
        access.requireMember(tripId);
        jdbc.sql("SELECT id FROM trips WHERE id = ? FOR NO KEY UPDATE").param(tripId).query(Integer.class).optional();
        return access.requireMember(tripId);
    }

    private Expense find(int id) {
        return jdbc.sql(SELECT + "WHERE e.id = ?").param(id).query(Expense.class).single();
    }

    /**
     * 낸 사람은 이 여행에서 정산에 넣는 일행이다. 아니면 {@link Settlement#of}가 계산하지 못한다.
     * 이름만 적은 사람과 나간 사람은 되고, 아직 수락하지 않은 사람은 안 된다.
     * 저장할 때까지 일행의 줄을 잠가서, 그사이에 정산에서 빠지지 않게 한다.
     */
    private void checkPayer(int tripId, Integer payerId) {
        if (payerId != null && jdbc.sql("""
                SELECT p.id FROM trip_members p
                WHERE p.id = ? AND p.trip_id = ? AND %s FOR SHARE
                """.formatted(IN_SETTLEMENT)).params(payerId, tripId).query(Integer.class).optional().isEmpty()) {
            throw bad("낸 사람은 이 여행에서 정산에 넣는 일행이어야 한다");
        }
    }

    private static Input read(Map<String, Object> body) {
        String name = text(body.get("name"), NAME_MAX, "지출 항목은 1자부터 30자까지다");
        if (name == null) {
            throw bad("지출 항목은 1자부터 30자까지다");
        }
        if (!(body.get("amount") instanceof Integer amount) || amount < 1 || amount > AMOUNT_MAX) {
            throw bad("금액은 1원부터 999,999,999원까지의 정수다");
        }
        Object payerId = body.get("payerId");
        if (payerId != null && !(payerId instanceof Integer)) {
            throw bad("낸 사람은 일행 번호다");
        }
        return new Input(name, amount, (Integer) payerId, date(body.get("spentOn")),
                text(body.get("memo"), MEMO_MAX, "메모는 60자까지다"));
    }

    /** 앞뒤 공백을 뺀 글. 보이는 글자가 없으면 null이고, 글자가 아니거나 제어 문자가 있거나 너무 길면 400이다. */
    private static String text(Object value, int max, String message) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof String input)) {
            throw bad(message);
        }
        String text = input.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        // \p{Cs}는 짝이 없는 이모지 반쪽이다. DB에 넣을 수 없다
        if (text.matches("(?s).*[\\p{Cc}\\p{Cs}].*") || text.length() > max) {
            throw bad(message);
        }
        return text.matches("[\\s\\p{Z}\\p{Cf}]*") ? null : text;
    }

    private static LocalDate date(Object value) {
        if (value == null) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse((String) value);
            // 해를 잘못 적은 것을 막는다. 여행 날짜와는 비교하지 않는다. 표를 미리 사기도 한다
            if (date.getYear() >= 1900 && date.getYear() <= 2100) {
                return date;
            }
        } catch (ClassCastException | DateTimeParseException e) {
            // 아래에서 400을 준다
        }
        throw bad("날짜는 2027-01-14 모양이다");
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
