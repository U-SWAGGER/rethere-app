package com.rethere.review.application.service;

import com.rethere.review.application.port.MemberPort;
import com.rethere.review.application.port.PlacePort;
import com.rethere.review.application.port.PlacePort.PlaceLabel;
import com.rethere.review.application.port.ReviewReader;
import com.rethere.review.application.port.ReviewReader.ReportRow;
import com.rethere.review.application.usecase.ReportQueryUseCase;
import com.rethere.review.application.usecase.ReportView;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReportQueryService implements ReportQueryUseCase {

    private final ReviewReader reviews;
    private final PlacePort places;
    private final MemberPort members;

    ReportQueryService(ReviewReader reviews, PlacePort places, MemberPort members) {
        this.reviews = reviews;
        this.places = places;
        this.members = members;
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public List<ReportView> waiting() {
        List<ReportRow> rows = reviews.waitingReports();
        Map<Integer, PlaceLabel> labels = places.labels(rows.stream().map(ReportRow::placeId).distinct().toList());
        Map<Integer, String> names = members.nicknames(
                rows.stream().map(ReportRow::userId).filter(Objects::nonNull).distinct().toList());
        return rows.stream().map(r -> {
            PlaceLabel place = labels.get(r.placeId());
            return new ReportView(r.id(), r.reviewId(), r.reason(), r.note(), r.createdAt(), r.placeId(), place.name(),
                    place.open(), r.userId(), names.get(r.userId()), r.visitedOn(), r.rating(), r.content());
        }).toList();
    }
}
