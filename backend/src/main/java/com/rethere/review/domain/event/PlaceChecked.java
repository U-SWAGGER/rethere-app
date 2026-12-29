package com.rethere.review.domain.event;

import com.rethere.global.domain.DomainEvent;

/**
 * 현장이 확인됨. 이 장소의 확인 기록이 더해지거나 바뀌거나 빠졌다. 저장한 뒤에 내고, 듣는 쪽은 같은 트랜잭션에서 마지막 확인일을 다시 계산한다.
 * 날짜는 담지 않는다. 두 사람이 함께 쓰면 옛 날짜가 남을 수 있다 (docs/20 6장).
 */
public record PlaceChecked(int placeId) implements DomainEvent {
}
