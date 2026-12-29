package com.rethere.review.application.port;

import com.rethere.review.domain.model.Spot;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 리뷰가 촬영지에 바라는 것. */
public interface PlacePort {

    /** 리뷰를 쓰는 장소. 숨긴 곳은 비어 있다. */
    Optional<Spot> findSpot(int placeId);

    /** 위치를 공개하는 곳인가. 숨긴 곳은 비어 있다. */
    Optional<Boolean> findLocationOpen(int placeId);

    /** 내 기록에 보여줄 장소. 숨긴 곳은 빠진다. */
    Map<Integer, VisiblePlace> visible(Collection<Integer> placeIds);

    /** 장소마다 거기서 찍은 작품. 숨긴 것은 빠지고 번호 순서다. 보이는 장소만 넘긴다. */
    Map<Integer, List<PlaceWork>> works(Collection<Integer> placeIds);

    /** 숨긴 곳의 이름도 준다. 관리자에게만 보여준다. */
    Map<Integer, PlaceLabel> labels(Collection<Integer> placeIds);

    record VisiblePlace(int id, String name, String visitState, String access, BigDecimal latitude,
            BigDecimal longitude, boolean locationOpen) {
    }

    record PlaceWork(int id, String title) {
    }

    record PlaceLabel(String name, boolean open) {
    }
}
