package com.rethere.settlement.application.usecase;

import java.time.LocalDate;

/** payerId는 일행 번호(trip_members)다. 낸 사람, 날짜, 메모는 적지 않았으면 null이다. */
public record ExpenseView(Integer id, String name, int amount, Integer payerId, String payerName, LocalDate spentOn,
        String memo) {
}
