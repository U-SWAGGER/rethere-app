package com.rethere.review.application.service;

import com.rethere.global.access.AdminAccess;
import com.rethere.global.domain.NotFoundException;
import com.rethere.review.application.command.ResolveReportCommand;
import com.rethere.review.application.command.SendReportCommand;
import com.rethere.review.application.port.ChangeLogPort;
import com.rethere.review.application.port.MemberPort;
import com.rethere.review.application.port.PlacePort;
import com.rethere.review.application.usecase.ReportCommandUseCase;
import com.rethere.review.domain.event.PlaceChecked;
import com.rethere.review.domain.model.Report;
import com.rethere.review.domain.model.Resolution;
import com.rethere.review.domain.model.Review;
import com.rethere.review.domain.repository.ReportRepository;
import com.rethere.review.domain.repository.ReviewRepository;
import com.rethere.review.domain.repository.StatusCheckRepository;
import java.time.Clock;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReportCommandService implements ReportCommandUseCase {

    private final ReportRepository reports;
    private final ReviewRepository reviews;
    private final StatusCheckRepository checks;
    private final PlacePort places;
    private final MemberPort members;
    private final ChangeLogPort changes;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final AdminAccess access;

    ReportCommandService(ReportRepository reports, ReviewRepository reviews, StatusCheckRepository checks,
            PlacePort places, MemberPort members, ChangeLogPort changes, ApplicationEventPublisher events, Clock clock,
            AdminAccess access) {
        this.reports = reports;
        this.reviews = reviews;
        this.checks = checks;
        this.places = places;
        this.members = members;
        this.changes = changes;
        this.events = events;
        this.clock = clock;
        this.access = access;
    }

    @Override
    @Transactional
    public void send(SendReportCommand command) {
        Report report = Report.write(command.values());
        int me = members.requireMe();
        if (report.forReview()) {
            requireReportable(report.reviewId(), me);
        } else {
            places.findSpot(report.placeId()).orElseThrow(NotFoundException::new).requireFixable();
        }
        members.lock(me);
        // 이미 신고한 것은 새로 보내는 것이 아니다
        if (report.forReview() && reports.exists(report.reviewId(), me)) {
            return;
        }
        Report.requireRoom(reports.countLastDay(me));
        reports.add(report, me);
    }

    private void requireReportable(int reviewId, int me) {
        Review review = reviews.find(reviewId).orElseThrow(NotFoundException::new);
        // 장소 화면에 나오지 않는 리뷰는 없는 것과 같다
        if (!places.findLocationOpen(review.placeId()).orElse(false)) {
            throw new NotFoundException();
        }
        review.requireReportableBy(me);
    }

    @Override
    @Transactional
    public void resolve(ResolveReportCommand command) {
        Integer reviewId = reports.find(command.id()).orElseThrow(NotFoundException::new).reviewId();
        Resolution resolution = Resolution.read(command.values(), reviewId != null);

        // 리뷰, 신고의 순서로 잠근다. 탈퇴와 완전히 지우기도 리뷰를 지우면서 신고를 지운다
        Review review = reviewId == null ? null
                : reviews.findAnyForUpdate(reviewId).orElseThrow(NotFoundException::new);
        Report report = reports.findForUpdate(command.id()).orElseThrow(NotFoundException::new);
        if (review != null) {
            access.members(List.of(review.userId()));
        }
        report.requireWaiting(review != null && review.deleted());
        if (resolution.accept() && review != null) {
            deleteReview(review, resolution.notVisited());
        } else {
            reports.close(command.id(), resolution.accept());
        }
    }

    /** 쓴 사람이 지울 때처럼 바로 숨기고 30일 뒤에 완전히 지운다. 쓴 사람에게 알리지 않는다 [결정]. */
    private void deleteReview(Review review, boolean notVisited) {
        reviews.hide(review.id(), clock.instant());
        changes.reviewDeleted(review.id(), members.requireMe());
        reports.acceptAll(review.id());
        // 가지 않고 쓴 것이면 확인 기록도 뺀다 (docs/04 규칙 2)
        if (notVisited) {
            checks.removeByReview(review.id());
            events.publishEvent(new PlaceChecked(review.placeId()));
        }
    }
}
