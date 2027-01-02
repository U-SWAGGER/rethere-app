package com.rethere.review.presentation;

import com.rethere.global.access.AdminAccess;
import com.rethere.review.application.command.ResolveReportCommand;
import com.rethere.review.application.usecase.ReportCommandUseCase;
import com.rethere.review.application.usecase.ReportQueryUseCase;
import com.rethere.review.application.usecase.ReportView;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 관리자가 리뷰 신고와 정보 고치기 요청을 보고 처리한다. 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다. */
@RestController
@RequestMapping("/api/admin/reports")
class AdminReportController {

    private final ReportCommandUseCase commands;
    private final ReportQueryUseCase queries;
    private final AdminAccess access;

    AdminReportController(ReportCommandUseCase commands, ReportQueryUseCase queries, AdminAccess access) {
        this.commands = commands;
        this.queries = queries;
        this.access = access;
    }

    @GetMapping
    List<ReportView> list() {
        List<ReportView> found = queries.waiting();
        access.members(found.stream().map(ReportView::userId).toList());
        return found;
    }

    /**
     * { "accept": false }면 그대로 두고 이 신고나 요청만 닫는다. 고치기 요청의 { "accept": true }는 장소 자료에서 고쳤다는 뜻이고,
     * 여기서 장소를 바꾸지는 않는다.
     *
     * <p>리뷰 신고의 { "accept": true, "notVisited": true나 false }는 리뷰를 지운다. 같은 리뷰의 다른 신고도 함께 끝난다.
     * notVisited가 참이면 가지 않고 쓴 것이므로 확인 기록도 빼고 마지막 확인일을 다시 계산한다 (docs/04 규칙 2).
     *
     * <p>잘못된 값은 400, 없는 번호는 404, 이미 처리했거나 그사이 지운 리뷰는 409다.
     */
    @PostMapping("/{id}/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resolve(@PathVariable int id, @RequestBody Map<String, Object> body) {
        commands.resolve(new ResolveReportCommand(id, body));
    }
}
