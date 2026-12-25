package com.rethere.place;

import com.rethere.place.PlaceRepository.SceneRow;
import com.rethere.work.Work;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class PlaceController {

    private final PlaceRepository places;

    PlaceController(PlaceRepository places) {
        this.places = places;
    }

    /**
     * locationOpen이 거짓이면 이름, 유형, 안내, 동까지의 주소, 현재 상태, 작품 이름만 있고 나머지는 null이거나 비어 있다.
     * closedDays가 null이면 "휴무일 정보 없음"이다.
     */
    record PlaceDetail(Integer id, String name, String type, String notice, String address, boolean addressOld,
            boolean gone, Place.VisitState visitState, boolean addable, boolean locationOpen, BigDecimal latitude, BigDecimal longitude,
            List<String> aliases, Status status, ClosedDays closedDays, List<PlaceWork> works) {
    }

    /** 모르는 값은 "모름"이다. lastCheckedOn이 null이면 "확인 중"이다. */
    record Status(String existence, String access, String business, LocalDate lastCheckedOn) {
    }

    record ClosedDays(String days, String checked) {
    }

    /** checked는 확인 아이콘을 붙이는지다. scenes는 다듬은 장면 설명이다. */
    record PlaceWork(Integer id, String title, String type, Integer year, boolean checked, String notice,
            List<String> scenes) {
    }

    @GetMapping("/api/places/{id}")
    PlaceDetail detail(@PathVariable Integer id) {
        // 숨긴 장소인지 없는 번호인지 알 수 없게 이유를 적지 않는다
        Place place = places.findVisible(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean open = place.isLocationOpen();
        return new PlaceDetail(place.getId(), place.getName(), place.getPlaceType(), place.getNotice(),
                place.getAddress(), place.isAddressOld(), place.isGone(), place.getVisitState(), place.isAddable(), open,
                place.getLatitude(), place.getLongitude(), open ? places.findAliases(id) : List.of(),
                status(place),
                place.getClosedDays() == null ? null
                        : new ClosedDays(place.getClosedDays(), place.getClosedDaysChecked()),
                works(id, open));
    }

    private Status status(Place place) {
        return places.findStatus(place.getId())
                .map(s -> new Status(s.getExistence(), s.getAccess(), s.getBusiness(), place.getLastCheckedOn()))
                .orElse(new Status("모름", "모름", "모름", null));
    }

    private List<PlaceWork> works(Integer id, boolean open) {
        List<Appearance> appearances = places.findAppearances(id);
        if (!open) {
            return appearances.stream().map(Appearance::getWork)
                    .map(w -> new PlaceWork(w.getId(), w.getTitle(), null, null, false, null, List.of())).toList();
        }
        List<SceneRow> scenes = places.findScenes(appearances.stream().map(Appearance::getId).toList());
        return appearances.stream().map(a -> {
            Work w = a.getWork();
            return new PlaceWork(w.getId(), w.getTitle(), w.getType(), w.getYear(), a.isChecked(), a.getNotice(),
                    scenes.stream().filter(s -> s.getAppearanceId().equals(a.getId()))
                            .map(SceneRow::getDescription).toList());
        }).toList();
    }
}
