package com.rethere.settlement;

import com.rethere.trip.TripAccess;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 누가 누구에게 얼마를 보낼지 보여준다. 저장하지 않고 볼 때마다 {@link Settlement}로 계산한다. 응답의 모양은 docs/18에 있다.
 */
@RestController
@RequestMapping("/api/trips/{tripId}/settlement")
class SettlementController {

    private static final Logger log = LoggerFactory.getLogger(SettlementController.class);

    private final JdbcClient jdbc;
    private final TripAccess access;

    SettlementController(JdbcClient jdbc, TripAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    /** 정산에 넣는 일행. id는 일행 번호(trip_members)다. */
    record Member(Integer id, String name, String status) {
    }

    /**
     * @param revision 정산 버전. 지출 목록의 버전과 같아야 같은 때의 것이다
     * @param perPerson 참고 금액. 남는 원은 그 지출을 낸 사람이 내서, 실제로 부담하는 금액과 몇 원 다를 수 있다
     * @param missingPayers 0이 아니면 보낼 돈을 계산하지 않은 것이다. 0인데 transfers가 비어 있으면 보낼 돈이 없는 것이다
     * @param me 나의 일행 번호. 정산에서 빠졌으면 members에 없다
     */
    record Result(long revision, long total, int memberCount, long perPerson, int missingPayers, int me,
            List<Member> members, List<Settlement.Transfer> transfers) {
    }

    /** 여러 문장으로 읽으므로 그사이에 저장된 것이 섞이지 않게 REPEATABLE_READ로 연다. */
    @GetMapping
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public Result get(@PathVariable int tripId) {
        int me = access.requireMember(tripId);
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

        if (members.isEmpty()) {
            if (expenses.isEmpty()) {
                return new Result(revision, 0, 0, 0, 0, me, members, List.of());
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
        return new Result(revision, result.total(), result.memberCount(), result.perPerson(), result.missingPayers(), me,
                members, result.transfers());
    }
}
