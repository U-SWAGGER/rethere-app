package com.rethere.settlement;

import com.rethere.trip.TripAccess;
import com.rethere.trip.TripLock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 정산과 송금 확인. 정산은 저장하지 않고 볼 때마다 {@link Settlement}로 계산하고, 누가 눌렀는지만 저장한다.
 * 실제로 돈이 오갔는지는 알 수 없다. 요청과 응답의 모양은 docs/18에 있다.
 */
@RestController
@RequestMapping("/api/trips/{tripId}/settlement")
class SettlementController {

    private static final Logger log = LoggerFactory.getLogger(SettlementController.class);

    private final JdbcClient jdbc;
    private final TripAccess access;
    private final TripLock lock;

    SettlementController(JdbcClient jdbc, TripAccess access, TripLock lock) {
        this.jdbc = jdbc;
        this.access = access;
        this.lock = lock;
    }

    /** 정산에 넣는 일행. id는 일행 번호(trip_members)다. */
    record Member(Integer id, String name, String status) {
    }

    /**
     * @param sent 보낼 사람이 "송금 완료"를 눌렀다
     * @param received 받을 사람이 "받았어요"를 눌렀다
     * @param done 받을 사람이 눌렀거나, 받을 사람이 누를 수 없을 때(이름만, 나감) 보낼 사람이 눌렀다
     * @param checkable 두 사람 중 누를 수 있는 사람이 있다
     */
    record Transfer(int fromId, int toId, long amount, boolean sent, boolean received, boolean done,
            boolean checkable) {
    }

    /** 정산이 바뀌어 풀린 확인. type은 SENT나 RECEIVED다. 정산에서 뺀 사람일 수도 있어서 이름도 준다. */
    record PreviousCheck(int fromId, String fromName, int toId, String toName, String type, long amount,
            OffsetDateTime checkedAt) {
    }

    /** 저장된 확인. */
    private record Check(int fromId, String fromName, int toId, String toName, String type, long amount, long revision,
            OffsetDateTime checkedAt) {

        /** 버전만 봐도 되지만, 계산하는 코드가 바뀌면 버전이 그대로여도 금액이 달라질 수 있어서 금액도 본다. */
        boolean matches(Settlement.Transfer transfer, long now) {
            return revision == now && fromId == transfer.fromId() && toId == transfer.toId()
                    && amount == transfer.amount();
        }
    }

    enum State {
        /** 낸 사람이 비어 있는 지출이 있어 계산하지 않았다. */
        MISSING_PAYERS,
        NOTHING_TO_SEND,
        IN_PROGRESS,
        /** 두 사람 모두 누를 수 없는 송금만 남았다. */
        UNCHECKABLE_LEFT,
        DONE
    }

    /**
     * @param revision 정산 버전. 확인을 누르거나 되돌릴 때 그대로 보낸다
     * @param perPerson 참고 금액. 남는 원은 그 지출을 낸 사람이 내서, 실제로 부담하는 금액과 몇 원 다를 수 있다
     * @param missingPayers 0이 아니면 보낼 돈을 계산하지 않은 것이다. 0인데 transfers가 비어 있으면 보낼 돈이 없는 것이다
     * @param me 나의 일행 번호. 정산에서 빠졌으면 members에 없다
     */
    record Result(long revision, State state, long total, int memberCount, long perPerson, int missingPayers, int me,
            List<Member> members, List<Transfer> transfers, List<PreviousCheck> previousChecks) {
    }

    @GetMapping
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public Result get(@PathVariable int tripId) {
        return calculate(tripId, access.requireMember(tripId));
    }

    /** 화면에서 본 정산이 지금과 다르면 저장하지 않고 409를 준다. 화면은 다시 불러와서 보여주고, 저절로 다시 누르지 않는다. */
    @PutMapping("/checks")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result check(@PathVariable int tripId, @RequestBody Map<String, Object> body) {
        long fromId = number(body, "fromId");
        long toId = number(body, "toId");
        long amount = number(body, "amount");
        long revision = number(body, "revision");
        String type = type(body.get("type"));
        int me = lock.requireMember(tripId);
        requireParty(me, fromId, toId, type);
        Result now = calculate(tripId, me);
        if (now.revision() != revision || now.transfers().stream().noneMatch(transfer ->
                transfer.fromId() == fromId && transfer.toId() == toId && transfer.amount() == amount)) {
            throw changed();
        }
        // 이미 누른 것을 또 보내면 누른 시각을 바꾸지 않는다
        jdbc.sql("""
                INSERT INTO settlement_checks AS c (trip_id, from_id, to_id, type, amount, revision)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (trip_id, from_id, to_id, type) DO UPDATE
                SET amount = EXCLUDED.amount, revision = EXCLUDED.revision, checked_at = now()
                WHERE (c.amount, c.revision) IS DISTINCT FROM (EXCLUDED.amount, EXCLUDED.revision)
                """).params(tripId, fromId, toId, type, amount, revision).update();
        return calculate(tripId, me);
    }

    /** 내가 누른 것만 되돌린다. 정산이 바뀌어 풀린 확인을 지울 때도 쓴다. 이미 없으면 그대로 200이다. */
    @DeleteMapping("/checks")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result uncheck(@PathVariable int tripId, @RequestParam int fromId, @RequestParam int toId,
            @RequestParam String type, @RequestParam long revision) {
        type(type);
        int me = lock.requireMember(tripId);
        requireParty(me, fromId, toId, type);
        // 옛 화면에서 되돌리면, 그 뒤에 새 금액으로 다시 누른 확인이 지워질 수 있다
        if (calculate(tripId, me).revision() != revision) {
            throw changed();
        }
        jdbc.sql("DELETE FROM settlement_checks WHERE trip_id = ? AND from_id = ? AND to_id = ? AND type = ?")
                .params(tripId, fromId, toId, type).update();
        return calculate(tripId, me);
    }

    /** 만든 사람도 다른 사람 대신 누를 수 없다. */
    private static void requireParty(int me, long fromId, long toId, String type) {
        if (me != (type.equals("SENT") ? fromId : toId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "보낼 사람은 보냈다고, 받을 사람은 받았다고만 누를 수 있다");
        }
    }

    private static long number(Map<String, Object> body, String name) {
        Object value = body.get(name);
        if (!(value instanceof Integer || value instanceof Long)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, name + "은(는) 정수다");
        }
        return ((Number) value).longValue();
    }

    private static String type(Object value) {
        if (!"SENT".equals(value) && !"RECEIVED".equals(value)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "type은 SENT나 RECEIVED다");
        }
        return (String) value;
    }

    private static ResponseStatusException changed() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "정산이 바뀌었다. 다시 불러와서 확인해야 한다");
    }

    /**
     * 여러 문장으로 읽으므로 그사이에 정산이 바뀌면 안 된다. 부르는 쪽이 둘 중 하나를 해야 한다.
     * 보기만 하면 REPEATABLE_READ로 열고, 저장하려면 READ_COMMITTED로 열어 여행의 줄을 먼저 잠근다.
     * 잠그면 정산을 바꾸는 저장은 버전을 올리는 곳(V11의 트리거)에서 기다린다.
     */
    private Result calculate(int tripId, int me) {
        long revision = jdbc.sql("SELECT settlement_revision FROM trips WHERE id = ?").param(tripId)
                .query(Long.class).single();
        List<Member> members = jdbc.sql("""
                SELECT p.id, %s AS name, p.status
                FROM trip_members p LEFT JOIN users u ON u.id = p.user_id
                WHERE p.trip_id = ? AND %s
                ORDER BY p.id
                """.formatted(ExpenseController.MEMBER_NAME, ExpenseController.IN_SETTLEMENT)).param(tripId)
                .query(Member.class).list();
        List<Settlement.Expense> expenses = jdbc.sql("SELECT amount, payer_id FROM expenses WHERE trip_id = ?")
                .param(tripId).query(Settlement.Expense.class).list();
        String name = "(SELECT " + ExpenseController.MEMBER_NAME
                + " FROM trip_members p LEFT JOIN users u ON u.id = p.user_id WHERE p.id = ";
        List<Check> checks = jdbc.sql("""
                SELECT c.from_id, %s c.from_id) AS from_name, c.to_id, %s c.to_id) AS to_name, c.type, c.amount,
                    c.revision, c.checked_at
                FROM settlement_checks c WHERE c.trip_id = ? ORDER BY c.checked_at, c.from_id, c.to_id, c.type
                """.formatted(name, name)).param(tripId).query(Check.class).list();

        if (members.isEmpty()) {
            if (expenses.isEmpty()) {
                return new Result(revision, State.NOTHING_TO_SEND, 0, 0, 0, 0, me, members, List.of(),
                        previous(checks));
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "정산에 넣는 일행이 없어 나눌 수 없다");
        }
        Set<Integer> ids = members.stream().map(Member::id).collect(Collectors.toSet());
        if (!expenses.stream().map(Settlement.Expense::payerId).filter(Objects::nonNull).allMatch(ids::contains)) {
            // 우리 API로는 생기지 않는다. 사람을 몰래 더하면 모두의 금액이 바뀌므로 계산하지 않는다
            log.warn("정산에 넣지 않는 일행이 낸 지출이 있다. 여행 {}", tripId);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "정산에 넣지 않는 일행이 낸 지출이 있다. 낸 사람을 고쳐야 한다");
        }
        Settlement result = Settlement.of(ids, expenses);
        Set<Integer> joined = members.stream().filter(member -> member.status().equals("JOINED")).map(Member::id)
                .collect(Collectors.toSet());
        List<Transfer> transfers = result.transfers().stream().map(transfer -> {
            Set<String> pressed = checks.stream().filter(check -> check.matches(transfer, revision))
                    .map(Check::type).collect(Collectors.toSet());
            boolean sent = pressed.contains("SENT");
            boolean received = pressed.contains("RECEIVED");
            boolean receiverCan = joined.contains(transfer.toId());
            return new Transfer(transfer.fromId(), transfer.toId(), transfer.amount(), sent, received,
                    received || sent && !receiverCan, receiverCan || joined.contains(transfer.fromId()));
        }).toList();
        List<Check> old = checks.stream().filter(check -> result.transfers().stream()
                .noneMatch(transfer -> check.matches(transfer, revision))).toList();
        return new Result(revision, state(result.missingPayers(), transfers), result.total(), result.memberCount(),
                result.perPerson(), result.missingPayers(), me, members, transfers, previous(old));
    }

    private static List<PreviousCheck> previous(List<Check> checks) {
        return checks.stream().map(check -> new PreviousCheck(check.fromId(), check.fromName(), check.toId(),
                check.toName(), check.type(), check.amount(), check.checkedAt())).toList();
    }

    private static State state(int missingPayers, List<Transfer> transfers) {
        if (missingPayers > 0) {
            return State.MISSING_PAYERS;
        }
        if (transfers.isEmpty()) {
            return State.NOTHING_TO_SEND;
        }
        List<Transfer> left = transfers.stream().filter(transfer -> !transfer.done()).toList();
        if (left.isEmpty()) {
            return State.DONE;
        }
        return left.stream().anyMatch(Transfer::checkable) ? State.IN_PROGRESS : State.UNCHECKABLE_LEFT;
    }
}
