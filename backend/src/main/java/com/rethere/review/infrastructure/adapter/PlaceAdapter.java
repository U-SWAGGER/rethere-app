package com.rethere.review.infrastructure.adapter;

import com.rethere.place.application.usecase.PlaceQueryUseCase;
import com.rethere.place.application.usecase.PlaceQueryUseCase.PlaceLabelView;
import com.rethere.place.application.usecase.PlaceQueryUseCase.PlaceView;
import com.rethere.place.application.usecase.PlaceQueryUseCase.PlaceWorkView;
import com.rethere.review.application.port.PlacePort;
import com.rethere.review.domain.model.Spot;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 촬영지의 문을 부르고 리뷰의 말로 바꾼다. */
@Component
class PlaceAdapter implements PlacePort {

    private final PlaceQueryUseCase places;

    PlaceAdapter(PlaceQueryUseCase places) {
        this.places = places;
    }

    @Override
    public Optional<Spot> findSpot(int placeId) {
        return places.findVisible(placeId).map(p -> new Spot(placeId, p.locationOpen(),
                places.works(List.of(placeId)).stream().map(PlaceWorkView::workId).collect(Collectors.toSet())));
    }

    @Override
    public Optional<Boolean> findLocationOpen(int placeId) {
        return places.findVisible(placeId).map(PlaceView::locationOpen);
    }

    @Override
    public Map<Integer, VisiblePlace> visible(Collection<Integer> placeIds) {
        return places.findAllVisible(placeIds).stream().collect(Collectors.toMap(PlaceView::id,
                p -> new VisiblePlace(p.id(), p.name(), p.visitState(), p.access(), p.latitude(), p.longitude(),
                        p.locationOpen())));
    }

    @Override
    public Map<Integer, List<PlaceWork>> works(Collection<Integer> placeIds) {
        return places.works(placeIds).stream().collect(Collectors.groupingBy(PlaceWorkView::placeId,
                Collectors.mapping(w -> new PlaceWork(w.workId(), w.title()), Collectors.toList())));
    }

    @Override
    public Map<Integer, PlaceLabel> labels(Collection<Integer> placeIds) {
        return places.labels(placeIds).stream()
                .collect(Collectors.toMap(PlaceLabelView::id, p -> new PlaceLabel(p.name(), p.open())));
    }
}
