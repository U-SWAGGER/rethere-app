package com.rethere.review.application.port;

/** 관리자가 한 일을 이력에 남긴다. */
public interface ChangeLogPort {

    void reviewDeleted(int reviewId, int adminId);
}
