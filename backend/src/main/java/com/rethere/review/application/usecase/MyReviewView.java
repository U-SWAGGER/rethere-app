package com.rethere.review.application.usecase;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 내가 쓴 리뷰. status의 값은 V22에 있다.
 *
 * @param edited 쓴 뒤에 고쳤는지
 * @param place null이면 나중에 숨긴 곳, "볼 수 없는 장소"다. 이때는 works도 비어 있다. 내가 적은 글과 고른 것은 그대로 준다
 * @param works 비어 있어도 noWork가 거짓이면 작품을 숨긴 것이다
 * @param photos 사진 번호. 사진을 보여줄 수 없는 장소면 비어 있다
 */
public record MyReviewView(Integer id, LocalDate visitedOn, int rating, String status, String statusNote, String content,
        boolean noWork, List<String> tags, boolean edited, MyPlace place, List<Work> works, List<Integer> photos) {

    /** 위치를 공개하지 않으면 좌표가 null이다. */
    public record MyPlace(Integer placeId, String name, String visitState, String access, BigDecimal latitude,
            BigDecimal longitude) {
    }

    public record Work(Integer id, String title) {
    }
}
