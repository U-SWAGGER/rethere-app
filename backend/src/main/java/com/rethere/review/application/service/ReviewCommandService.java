package com.rethere.review.application.service;

import com.rethere.global.domain.NotFoundException;
import com.rethere.review.application.command.ChangeReviewCommand;
import com.rethere.review.application.command.WriteReviewCommand;
import com.rethere.review.application.port.MemberPort;
import com.rethere.review.application.port.PhotoPort;
import com.rethere.review.application.port.PlacePort;
import com.rethere.review.application.port.TripPort;
import com.rethere.review.application.usecase.ReviewCommandUseCase;
import com.rethere.review.domain.event.PlaceChecked;
import com.rethere.review.domain.model.Review;
import com.rethere.review.domain.model.ReviewInput;
import com.rethere.review.domain.model.Spot;
import com.rethere.review.domain.model.StatusCheck;
import com.rethere.review.domain.repository.ReviewRepository;
import com.rethere.review.domain.repository.ReviewRepository.Purged;
import com.rethere.review.domain.repository.StatusCheckRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 리뷰, 확인 기록, 장소의 현재 상태(이벤트)의 순서로 잠근다. 관리자의 처리도 확인 기록을 장소보다 먼저 잠근다. */
@Service
class ReviewCommandService implements ReviewCommandUseCase {

    /** 오늘은 한국 날짜다. 서버의 시간대가 달라도 아침에 쓴 리뷰를 막지 않는다. */
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final ReviewRepository reviews;
    private final StatusCheckRepository checks;
    private final PlacePort places;
    private final TripPort trips;
    private final MemberPort members;
    private final PhotoPort photos;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ReviewCommandService(ReviewRepository reviews, StatusCheckRepository checks, PlacePort places, TripPort trips,
            MemberPort members, PhotoPort photos, ApplicationEventPublisher events, Clock clock) {
        this.reviews = reviews;
        this.checks = checks;
        this.places = places;
        this.trips = trips;
        this.members = members;
        this.photos = photos;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public int write(WriteReviewCommand command) {
        ReviewInput input = ReviewInput.read(command.values(), today());
        Spot spot = requireSpot(ReviewInput.placeId(command.values()), input);
        Integer tripId = ReviewInput.tripId(command.values());
        if (tripId != null) {
            trips.requireMember(tripId);
        }
        int id = reviews.add(Review.write(members.requireMe(), spot.placeId(), tripId, input));
        StatusCheck check = StatusCheck.write(spot.placeId(), id, input);
        checks.add(check);
        if (check.applied()) {
            events.publishEvent(new PlaceChecked(spot.placeId()));
        }
        return id;
    }

    @Override
    @Transactional
    public void change(ChangeReviewCommand command) {
        Review review = reviews.findMineForUpdate(command.id(), members.requireMe()).orElseThrow(NotFoundException::new);
        ReviewInput input = ReviewInput.read(command.values(), today());
        Spot spot = requireSpot(review.placeId(), input);
        review.change(input, spot.workIds(), clock.instant());
        reviews.update(review);
        checks.findByReviewForUpdate(command.id()).ifPresent(check -> {
            check.change(input);
            checks.update(check);
        });
        events.publishEvent(new PlaceChecked(review.placeId()));
    }

    @Override
    @Transactional
    public void remove(int id) {
        if (!reviews.hideMine(id, members.requireMe(), clock.instant())) {
            throw new NotFoundException();
        }
    }

    @Override
    @Transactional
    public int purge(int days) {
        Purged purged = reviews.purge(days);
        photos.deleteAfterCommit(purged.files());
        return purged.reviews();
    }

    private Spot requireSpot(int placeId, ReviewInput input) {
        Spot spot = places.findSpot(placeId).orElseThrow(NotFoundException::new);
        spot.requireReviewable();
        spot.requireWorks(input.workIds());
        return spot;
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), KOREA);
    }
}
