package com.rethere.settlement.application.service;

import com.rethere.global.domain.InvalidValueException;
import com.rethere.global.domain.NotFoundException;
import com.rethere.settlement.application.command.AddExpenseCommand;
import com.rethere.settlement.application.command.ChangeExpenseCommand;
import com.rethere.settlement.application.port.TripPort;
import com.rethere.settlement.application.usecase.ExpenseCommandUseCase;
import com.rethere.settlement.application.usecase.ExpenseView;
import com.rethere.settlement.domain.event.ExpenseChanged;
import com.rethere.settlement.domain.event.ExpenseChanged.Action;
import com.rethere.settlement.domain.model.Expense;
import com.rethere.settlement.domain.repository.ExpenseRepository;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 여행, 지출, 낸 사람의 순서로 잠근다. 순서가 다르면 서로 기다리다 멈춘다 (docs/18). */
@Service
class ExpenseCommandService implements ExpenseCommandUseCase {

    private final ExpenseRepository expenses;
    private final TripPort trips;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ExpenseCommandService(ExpenseRepository expenses, TripPort trips, ApplicationEventPublisher events, Clock clock) {
        this.expenses = expenses;
        this.trips = trips;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ExpenseView add(AddExpenseCommand command) {
        int me = trips.lockAsMember(command.tripId());
        Expense expense = Expense.write(command.tripId(), command.values());
        lockPayer(expense);
        Expense saved = expenses.add(expense, me, clock.instant());
        events.publishEvent(new ExpenseChanged(command.tripId(), me, Action.ADDED));
        return view(saved);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ExpenseView change(ChangeExpenseCommand command) {
        int me = trips.lockAsMember(command.tripId());
        Expense.requireChange(command.values());
        Expense expense = expenses.findForUpdate(command.tripId(), command.id()).orElseThrow(NotFoundException::new);
        expense.change(command.values());
        if (command.values().containsKey("payerId")) {
            lockPayer(expense);
        }
        expenses.update(expense, clock.instant());
        events.publishEvent(new ExpenseChanged(command.tripId(), me, Action.EDITED));
        return view(expense);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void remove(int tripId, int id) {
        int me = trips.lockAsMember(tripId);
        if (!expenses.remove(tripId, id)) {
            throw new NotFoundException();
        }
        events.publishEvent(new ExpenseChanged(tripId, me, Action.REMOVED));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void movePayer(int fromId, int toId) {
        expenses.changePayer(fromId, toId);
    }

    /** 이름만 적은 사람과 나간 사람은 되고, 아직 수락하지 않은 사람은 안 된다. */
    private void lockPayer(Expense expense) {
        if (expense.payerId() != null && !trips.lockPayer(expense.tripId(), expense.payerId())) {
            throw new InvalidValueException("낸 사람은 이 여행에서 정산에 넣는 일행이어야 한다");
        }
    }

    private ExpenseView view(Expense expense) {
        return ExpenseViews.of(expense, ExpenseViews.names(trips.members(expense.tripId())));
    }
}
