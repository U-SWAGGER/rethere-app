package com.rethere.review.presentation;

import com.rethere.review.application.command.SendReportCommand;
import com.rethere.review.application.usecase.ReportCommandUseCase;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 리뷰 신고와 장소의 정보 고치기 요청. 관리자가 보고 처리한다 (#56). */
@RestController
class ReportController {

    private final ReportCommandUseCase reports;

    ReportController(ReportCommandUseCase reports) {
        this.reports = reports;
    }

    /**
     * 리뷰 신고는 { "reviewId", "reason" }, 고치기 요청은 { "placeId", "reason", "note" }다. note는 빼도 된다.
     * 이미 신고한 리뷰를 또 신고해도 204이고 한 건 그대로다.
     *
     * <p>잘못된 값이나 내가 쓴 리뷰는 400, 볼 수 없는 리뷰나 장소는 404, 위치를 공개하지 않는 장소의 고치기 요청은 409,
     * 하루에 보낼 수 있는 수를 넘으면 429다.
     */
    @PostMapping("/api/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void report(@RequestBody Map<String, Object> body) {
        reports.send(new SendReportCommand(body));
    }
}
