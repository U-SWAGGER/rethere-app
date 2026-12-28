package com.rethere.settlement.application.usecase;

import com.rethere.settlement.application.command.AddExpenseCommand;
import com.rethere.settlement.application.command.ChangeExpenseCommand;

/** 지출을 적고 고치고 지운다. 참여한 일행이면 누가 적었든 한다. */
public interface ExpenseCommandUseCase {

    ExpenseView add(AddExpenseCommand command);

    ExpenseView change(ChangeExpenseCommand command);

    void remove(int tripId, int id);

    /** 이름만 적은 사람이 낸 지출을 가입한 일행에게 옮긴다. 권한은 여행이 이미 보았다. */
    void movePayer(int fromId, int toId);
}
