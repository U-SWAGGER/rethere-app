package com.rethere.review.domain.repository;

import com.rethere.review.domain.model.StatusCheck;
import java.time.LocalDate;
import java.util.Optional;

public interface StatusCheckRepository {

    void add(StatusCheck check);

    /** 저장이 끝날 때까지 잠근다. 관리자가 함께 처리해도 그 결과를 덮어쓰지 않는다. */
    Optional<StatusCheck> findByReviewForUpdate(int reviewId);

    void update(StatusCheck check);

    void removeByReview(int reviewId);

    /** 반영한 기록 가운데 가장 최근의 방문 날짜. 부를 때마다 DB에서 읽는다. */
    Optional<LocalDate> lastAppliedOn(int placeId);
}
