package com.rethere.review.application.usecase;

import java.util.List;

public interface ReportQueryUseCase {

    /** 관리자가 볼, 대기 중인 것만. 먼저 들어온 것부터다. 쓴 사람이 스스로 지운 리뷰의 신고는 할 일이 없으므로 뺀다. */
    List<ReportView> waiting();
}
