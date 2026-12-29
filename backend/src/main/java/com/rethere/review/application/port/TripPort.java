package com.rethere.review.application.port;

/** 리뷰가 여행에 바라는 것. */
public interface TripPort {

    /** 참여한 여행에만 리뷰를 붙일 수 있다. 아니면 404가 된다. */
    void requireMember(int tripId);
}
