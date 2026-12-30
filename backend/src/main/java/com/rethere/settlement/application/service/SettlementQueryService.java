package com.rethere.settlement.application.service;

import com.rethere.global.domain.DomainRuleViolationException;
import com.rethere.settlement.application.port.TripPort;
import com.rethere.settlement.application.port.TripPort.TripMember;
import com.rethere.settlement.application.usecase.ExpenseListView;
import com.rethere.settlement.application.usecase.ExpenseView;
import com.rethere.settlement.application.usecase.SettlementQueryUseCase;
import com.rethere.settlement.application.usecase.SettlementView;
import com.rethere.settlement.domain.model.Settlement;
import com.rethere.settlement.domain.repository.ExpenseRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 여러 문장으로 읽는 것은 그사이에 저장된 것이 섞이지 않게 REPEATABLE_READ로 연다. */
@Service
class SettlementQueryService implements SettlementQueryUseCase {

    private static final Logger log = LoggerFactory.getLogger(SettlementQueryService.class);

    private final ExpenseRepository expenses;
    private final TripPort trips;

    SettlementQueryService(ExpenseRepository expenses, TripPort trips) {
        this.expenses = expenses;
        this.trips = trips;
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public ExpenseListView expenses(int tripId) {
        trips.requireMember(tripId);
        Map<Integer, String> names = ExpenseViews.names(trips.members(tripId));
        List<ExpenseView> items = expenses.findByTrip(tripId).stream()
                .map(expense -> ExpenseViews.of(expense, names)).toList();
        return new ExpenseListView(trips.revision(tripId), items.stream().mapToLong(ExpenseView::amount).sum(), items);
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public SettlementView settlement(int tripId) {
        int me = trips.requireMember(tripId);
        List<TripMember> members = trips.members(tripId).stream().filter(TripMember::inSettlement).toList();
        Settlement result = calculate(tripId, members);
        return new SettlementView(trips.revision(tripId), result.total(), result.memberCount(), result.perPerson(),
                result.missingPayers(), me,
                members.stream().map(m -> new SettlementView.Member(m.id(), m.name(), m.status())).toList(),
                result.transfers().stream()
                        .map(t -> new SettlementView.Transfer(t.fromId(), t.toId(), t.amount())).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasExpenses(int tripId) {
        return expenses.existsInTrip(tripId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPaid(int memberId) {
        return expenses.existsByPayer(memberId);
    }

    private Settlement calculate(int tripId, List<TripMember> members) {
        try {
            return Settlement.ofTrip(members.stream().map(TripMember::id).collect(Collectors.toSet()),
                    expenses.findByTrip(tripId).stream()
                            .map(expense -> new Settlement.Expense(expense.amount(), expense.payerId())).toList());
        } catch (DomainRuleViolationException e) {
            // 우리 API로는 생기지 않는다. 생기면 사람이 지출을 고쳐야 한다. 까닭은 예외가 생긴 줄로 안다
            log.error("정산을 계산할 수 없다. 여행 {}", tripId, e);
            throw e;
        }
    }
}
