package com.rethere.settlement.domain.event;

import com.rethere.global.domain.DomainEvent;

/**
 * 지출이 바뀜. 일행(memberId, trip_members의 번호)이 지출을 적거나 고치거나 지웠다. 저장한 뒤에 내고, 듣는 쪽은 같은 트랜잭션에서
 * 변경 로그를 남긴다. 바뀐 내용은 담지 않는다 (docs/02).
 */
public record ExpenseChanged(int tripId, int memberId, Action action) implements DomainEvent {

    public enum Action { ADDED, EDITED, REMOVED }
}
