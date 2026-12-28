package com.rethere.trip.domain.event;

import com.rethere.global.domain.DomainEvent;

/**
 * 일행이 이어짐. 이름만 적은 사람(fromId)이 가입한 일행(toId)과 한 사람이 되었다. 두 번호 모두 일행 번호(trip_members)다.
 * 이름만 적은 줄을 지우기 전에 낸다. 듣는 쪽은 같은 트랜잭션에서 그 줄을 가리키는 것을 모두 옮겨야 한다.
 */
public record MemberLinked(int fromId, int toId) implements DomainEvent {
}
