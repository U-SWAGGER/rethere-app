package com.rethere.settlement.application.usecase;

import java.util.List;

/** revision은 정산 버전이다. 정산 조회의 revision과 같으면 두 응답의 금액과 낸 사람이 서로 맞다. */
public record ExpenseListView(long revision, long total, List<ExpenseView> items) {
}
