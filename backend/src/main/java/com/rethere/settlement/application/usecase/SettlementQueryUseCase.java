package com.rethere.settlement.application.usecase;

public interface SettlementQueryUseCase {

    /** 나중에 적은 것부터 준다. */
    ExpenseListView expenses(int tripId);

    /** 누가 누구에게 얼마를 보낼지. 저장하지 않고 볼 때마다 계산한다. */
    SettlementView settlement(int tripId);

    /** 여행에 지출이 하나라도 있는가. 여행이 묻는다. */
    boolean hasExpenses(int tripId);

    /** 이 일행이 낸 지출이 있는가. 여행이 묻는다. 일행의 줄을 잠근 다음에 물어야 방금 저장된 지출을 놓치지 않는다. */
    boolean hasPaid(int memberId);
}
