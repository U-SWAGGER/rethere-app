package com.rethere.review.application.usecase;

import java.util.List;

public interface ReviewQueryUseCase {

    /** 장소의 리뷰를 한 번에 주는 수 */
    int PAGE_SIZE = 10;

    /** 최근에 방문한 것부터 PAGE_SIZE개씩 준다. 지운 리뷰는 보여주지도 세지도 않는다. @param page 1부터다 */
    PlaceReviewsView ofPlace(int placeId, int page);

    /** 내가 쓴 리뷰. 최근에 방문한 것부터 모두 준다. */
    List<MyReviewView> mine();
}
