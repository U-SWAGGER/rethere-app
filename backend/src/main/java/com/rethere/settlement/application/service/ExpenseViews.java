package com.rethere.settlement.application.service;

import com.rethere.settlement.application.port.TripPort.TripMember;
import com.rethere.settlement.application.usecase.ExpenseView;
import com.rethere.settlement.domain.model.Expense;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 지출에 낸 사람의 이름을 붙인다. */
final class ExpenseViews {

    private ExpenseViews() {
    }

    static Map<Integer, String> names(List<TripMember> members) {
        return members.stream().collect(Collectors.toMap(TripMember::id, TripMember::name));
    }

    static ExpenseView of(Expense expense, Map<Integer, String> names) {
        return new ExpenseView(expense.id(), expense.name(), expense.amount(), expense.payerId(),
                names.get(expense.payerId()), expense.spentOn(), expense.memo());
    }
}
