package com.rethere.work;

import com.rethere.place.Appearance;
import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import com.rethere.place.PlaceRepository.SceneRow;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class WorkController {

    private final WorkRepository works;
    private final PlaceRepository places;

    WorkController(WorkRepository works, PlaceRepository places) {
        this.works = works;
        this.places = places;
    }

    /** 목록은 배열을 그대로 주지 않고 items에 담는다. 쪽 번호 같은 값을 나중에 더할 수 있다. */
    record WorkList(List<WorkItem> items) {
    }

    /** type은 드라마나 영화다. year는 공개 연도이고, 모르면 null이다. */
    record WorkItem(Integer id, String title, String type, Integer year, Integer placeCount) {
    }

    record WorkDetail(Integer id, String title, String type, Integer year, List<WorkPlace> places) {
    }

    /**
     * checked는 확인 아이콘을 붙이는지다. scenes는 다듬은 장면 설명이다. lastCheckedOn이 null이면 "확인 중"이다.
     * 위치를 공개하지 않는 장소는 locationOpen이 거짓이고 이 세 가지와 좌표가 비어 있다.
     */
    record WorkPlace(Integer id, String name, String address, BigDecimal latitude, BigDecimal longitude,
            Place.VisitState visitState, String access, LocalDate lastCheckedOn, boolean locationOpen, boolean checked, List<String> scenes) {
    }

    @GetMapping("/api/works")
    WorkList list() {
        return new WorkList(works.findList().stream()
                .map(row -> item(row.getWork(), row.getPlaceCount()))
                .toList());
    }

    private static WorkItem item(Work w, Integer placeCount) {
        return new WorkItem(w.getId(), w.getTitle(), w.getType(), w.getYear(), placeCount);
    }

    @GetMapping("/api/works/{id}")
    WorkDetail detail(@PathVariable Integer id) {
        List<Appearance> appearances = places.findPlacesOf(id);
        // 목록에서 뺀 작품도 없는 번호와 똑같이 다룬다. 숨긴 곳만 있다는 것을 알 수 없게 이유를 적지 않는다
        if (appearances.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        List<SceneRow> scenes = places.findScenes(appearances.stream()
                .filter(a -> a.getPlace().isLocationOpen()).map(Appearance::getId).toList());
        Work work = appearances.getFirst().getWork();
        return new WorkDetail(work.getId(), work.getTitle(), work.getType(), work.getYear(),
                appearances.stream().map(a -> place(a, scenes)).toList());
    }

    private static WorkPlace place(Appearance a, List<SceneRow> scenes) {
        Place p = a.getPlace();
        return new WorkPlace(p.getId(), p.getName(), p.getAddress(), p.getLatitude(), p.getLongitude(),
                p.getVisitState(), p.getAccess(), p.getLastCheckedOn(), p.isLocationOpen(), p.isLocationOpen() && a.isChecked(),
                scenes.stream().filter(s -> s.getAppearanceId().equals(a.getId())).map(SceneRow::getDescription)
                        .toList());
    }
}
