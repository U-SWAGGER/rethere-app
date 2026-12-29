package com.rethere.review.application.usecase;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 장소의 리뷰.
 *
 * @param total 리뷰 수
 * @param average 별점의 평균. 리뷰가 없으면 null이다
 * @param answers 현장 상태마다 고른 사람 수. 아무도 고르지 않은 것은 없다
 */
public record PlaceReviewsView(int total, BigDecimal average, Map<String, Integer> answers, List<Item> items) {

    /**
     * status와 tags의 값은 V22에 있다. "기타"에 적은 글은 관리자만 보므로 주지 않는다. works가 비어 있을 수 있다.
     *
     * @param edited 쓴 뒤에 고쳤는지
     * @param mine 내가 쓴 것인지
     * @param photos 사진 번호
     */
    public record Item(int id, String nickname, LocalDate visitedOn, int rating, String status, List<String> works,
            List<String> tags, String content, boolean edited, boolean mine, List<Integer> photos) {
    }
}
