package com.rethere.review.application.usecase;

import com.rethere.review.application.command.ResolveReportCommand;
import com.rethere.review.application.command.SendReportCommand;

public interface ReportCommandUseCase {

    /** 신고나 고치기 요청을 보낸다. 이미 신고한 리뷰를 또 신고하면 한 건 그대로다. */
    void send(SendReportCommand command);

    /** 관리자가 처리한다. 관리자인지는 여기서 보지 않는다. */
    void resolve(ResolveReportCommand command);
}
