package com.rethere.review.domain.repository;

import com.rethere.review.domain.model.Report;
import java.util.Optional;

public interface ReportRepository {

    void add(Report report, int userId);

    Optional<Report> find(int id);

    /** 저장이 끝날 때까지 잠근다. */
    Optional<Report> findForUpdate(int id);

    boolean exists(int reviewId, int userId);

    /** 지난 24시간 동안 보낸 신고와 요청의 수 */
    int countLastDay(int userId);

    void close(int id, boolean accepted);

    /** 이 리뷰의 기다리는 신고를 모두 받아들인 것으로 끝낸다. */
    void acceptAll(int reviewId);
}
