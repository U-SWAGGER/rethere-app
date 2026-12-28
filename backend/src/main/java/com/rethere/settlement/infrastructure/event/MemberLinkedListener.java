package com.rethere.settlement.infrastructure.event;

import com.rethere.settlement.application.usecase.ExpenseCommandUseCase;
import com.rethere.trip.domain.event.MemberLinked;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 일행이 이어지면 낸 사람을 옮긴다. 여행이 이름만 적은 줄을 지우기 전에, 같은 트랜잭션에서 끝나야 한다. 늦으면 외래 키가 막는다. */
@Component
class MemberLinkedListener {

    private final ExpenseCommandUseCase expenses;

    MemberLinkedListener(ExpenseCommandUseCase expenses) {
        this.expenses = expenses;
    }

    @EventListener
    void on(MemberLinked event) {
        expenses.movePayer(event.fromId(), event.toId());
    }
}
