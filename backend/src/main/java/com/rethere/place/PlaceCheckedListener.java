package com.rethere.place;

import com.rethere.review.domain.event.PlaceChecked;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 현장이 확인되면 마지막 확인일을 다시 계산한다. 같은 트랜잭션이라 리뷰와 확인일이 함께 저장되거나 함께 취소된다. */
@Component
class PlaceCheckedListener {

    private final LastChecked lastChecked;

    PlaceCheckedListener(LastChecked lastChecked) {
        this.lastChecked = lastChecked;
    }

    @EventListener
    void on(PlaceChecked event) {
        lastChecked.refresh(event.placeId());
    }
}
