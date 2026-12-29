package com.rethere.review.application.service;

import com.rethere.global.domain.InvalidValueException;
import com.rethere.global.domain.NotFoundException;
import com.rethere.review.application.port.MemberPort;
import com.rethere.review.application.port.PlacePort;
import com.rethere.review.application.port.PlacePort.PlaceWork;
import com.rethere.review.application.port.PlacePort.VisiblePlace;
import com.rethere.review.application.port.ReviewReader;
import com.rethere.review.application.port.ReviewReader.Row;
import com.rethere.review.application.port.ReviewReader.Summary;
import com.rethere.review.application.usecase.MyReviewView;
import com.rethere.review.application.usecase.PlaceReviewsView;
import com.rethere.review.application.usecase.ReviewQueryUseCase;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 이름과 작품은 번호를 모아 한 번에 묻는다. 나눠 읽는 사이에 저장된 것이 섞이지 않게 REPEATABLE_READ로 연다. */
@Service
class ReviewQueryService implements ReviewQueryUseCase {

    private static final int PAGE_MAX = 100_000;

    private final ReviewReader reviews;
    private final PlacePort places;
    private final MemberPort members;

    ReviewQueryService(ReviewReader reviews, PlacePort places, MemberPort members) {
        this.reviews = reviews;
        this.places = places;
        this.members = members;
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public PlaceReviewsView ofPlace(int placeId, int page) {
        if (page < 1 || page > PAGE_MAX) {
            throw new InvalidValueException("없는 쪽이다");
        }
        // 리뷰를 받은 뒤에 위치를 숨긴 곳이다. 글로 위치가 드러날 수 있다 (docs/11)
        if (!places.findLocationOpen(placeId).orElseThrow(NotFoundException::new)) {
            return new PlaceReviewsView(0, null, Map.of(), List.of());
        }
        Summary summary = reviews.summary(placeId);
        List<Row> rows = reviews.ofPlace(placeId, PAGE_SIZE, (page - 1) * PAGE_SIZE);
        Map<Integer, String> names = members.nicknames(rows.stream().map(Row::userId).distinct().toList());
        List<PlaceWork> works = places.works(List.of(placeId)).getOrDefault(placeId, List.of());
        Optional<Integer> me = members.findMe();
        return new PlaceReviewsView(summary.total(), summary.average(), reviews.answers(placeId), rows.stream()
                .map(r -> new PlaceReviewsView.Item(r.id(), names.get(r.userId()), r.visitedOn(), r.rating(), r.answer(),
                        seen(r, works).stream().map(PlaceWork::title).toList(), r.tags(), r.content(), r.edited(),
                        me.isPresent() && me.get() == r.userId(), r.photos()))
                .toList());
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public List<MyReviewView> mine() {
        List<Row> rows = reviews.ofUser(members.requireMe());
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Integer, VisiblePlace> visible = places.visible(rows.stream().map(Row::placeId).distinct().toList());
        Map<Integer, List<PlaceWork>> works = places.works(visible.keySet());
        return rows.stream().map(r -> {
            VisiblePlace p = visible.get(r.placeId());
            return new MyReviewView(r.id(), r.visitedOn(), r.rating(), r.answer(), r.note(), r.content(), r.noWork(),
                    r.tags(), r.edited(),
                    p == null ? null : new MyReviewView.MyPlace(p.id(), p.name(), p.visitState(), p.access(),
                            p.latitude(), p.longitude()),
                    seen(r, works.getOrDefault(r.placeId(), List.of())).stream()
                            .map(w -> new MyReviewView.Work(w.id(), w.title())).toList(),
                    p == null || !p.locationOpen() ? List.of() : r.photos());
        }).toList();
    }

    /** 보고 왔다고 고른 작품. 쓴 뒤에 숨긴 촬영 사실의 작품은 works에 없어서 빠진다. */
    private static List<PlaceWork> seen(Row review, List<PlaceWork> works) {
        return works.stream().filter(work -> review.workIds().contains(work.id())).toList();
    }
}
