package com.rethere.place.application.usecase;

/** 다른 컨텍스트에서 관리자가 한 일을 이력(change_logs)에 남기는 문. */
public interface ChangeLogCommandUseCase {

    /** 관리자가 리뷰를 지웠다. */
    void recordReviewDeleted(int reviewId, int adminId);
}
