package com.rethere.review.domain.model;

import com.rethere.global.domain.InvalidValueException;
import java.util.Map;
import java.util.Set;

/**
 * 관리자가 고른 처리 방법.
 *
 * @param notVisited 가지 않고 쓴 리뷰인가. 신고를 받아들일 때만 뜻이 있다
 */
public record Resolution(boolean accept, boolean notVisited) {

    /** 확인 기록을 뺄지 빠뜨린 요청을 어느 한쪽으로 짐작하지 않는다. 그래서 리뷰를 지울 때는 notVisited도 꼭 받는다. */
    public static Resolution read(Map<String, Object> values, boolean forReview) {
        boolean accept = Boolean.TRUE.equals(values.get("accept"));
        Set<String> keys = accept && forReview ? Set.of("accept", "notVisited") : Set.of("accept");
        if (!values.keySet().equals(keys) || !values.values().stream().allMatch(Boolean.class::isInstance)) {
            throw new InvalidValueException("처리 방법이 잘못됐다");
        }
        return new Resolution(accept, Boolean.TRUE.equals(values.get("notVisited")));
    }
}
