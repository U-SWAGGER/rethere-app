package com.rethere.review.domain.model;

import com.rethere.global.domain.DomainRuleViolationException;
import com.rethere.global.domain.InvalidValueException;
import java.util.Set;

/**
 * 리뷰를 쓰는 장소. 촬영지에 물어 온 것이고, 숨긴 곳은 없다.
 *
 * @param locationOpen 정확한 위치를 공개하는가. 아니면 글로 위치가 드러날 수 있어서 글과 사진을 받지도 보여주지도 않는다 (docs/11)
 * @param workIds 이 장소에서 고를 수 있는 작품
 */
public record Spot(int placeId, boolean locationOpen, Set<Integer> workIds) {

    public void requireReviewable() {
        if (!locationOpen) {
            throw new DomainRuleViolationException("리뷰를 받지 않는 장소다");
        }
    }

    public void requireFixable() {
        if (!locationOpen) {
            throw new DomainRuleViolationException("고치기 요청을 받지 않는 장소다");
        }
    }

    public void requireWorks(Set<Integer> chosen) {
        if (!workIds.containsAll(chosen)) {
            throw new InvalidValueException("이 장소에서 찍은 작품만 고를 수 있다");
        }
    }
}
