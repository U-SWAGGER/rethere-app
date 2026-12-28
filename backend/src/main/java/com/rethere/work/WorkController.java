package com.rethere.work;

import com.rethere.place.Appearance;
import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import com.rethere.place.PlaceRepository.SceneRow;
import com.rethere.work.WorkRepository.WorkRow;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class WorkController {

    private static final int PAGE_SIZE = 10;

    private final WorkRepository works;
    private final PlaceRepository places;

    WorkController(WorkRepository works, PlaceRepository places) {
        this.works = works;
        this.places = places;
    }

    /** total은 조건에 맞는 작품 수이고 pages는 쪽 수다. 마지막 쪽을 넘으면 items만 비어 있다. */
    record WorkList(List<WorkItem> items, long total, int pages) {
    }

    /** type은 드라마나 영화다. year는 공개 연도이고, 모르면 null이다. */
    record WorkItem(Integer id, String title, String type, Integer year, Integer placeCount) {
    }

    record WorkDetail(Integer id, String title, String type, Integer year, List<WorkPlace> places) {
    }

    /**
     * checked는 확인 아이콘을 붙이는지다. scenes는 다듬은 장면 설명이다. lastCheckedOn이 null이면 확인한 날이 없다.
     * 위치를 공개하지 않는 장소는 locationOpen이 거짓이고 이 세 가지와 좌표가 비어 있다.
     */
    record WorkPlace(Integer id, String name, String address, BigDecimal latitude, BigDecimal longitude,
            Place.VisitState visitState, String access, LocalDate lastCheckedOn, boolean locationOpen, boolean checked, List<String> scenes) {
    }

    /**
     * q는 작품 이름의 일부이고 띄어쓰기를 보지 않는다. decade는 2020, 2010, 2000이고, 1990은 1999년까지 전부다.
     * sort는 places(촬영지 많은 순), new, old, title이다. page는 1부터다.
     */
    @GetMapping("/api/works")
    WorkList list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String type,
            @RequestParam(required = false) Integer decade, @RequestParam(defaultValue = "places") String sort,
            @RequestParam(defaultValue = "1") int page) {
        if (!Set.of("", "드라마", "영화").contains(type) || !Set.of("places", "new", "old", "title").contains(sort)
                || (decade != null && !Set.of(1990, 2000, 2010, 2020).contains(decade)) || page < 1 || page > 9999) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "작품을 거르는 조건이 올바르지 않습니다");
        }
        // 제어 문자가 있으면 DB가 받지 않는다
        String name = q.replaceAll("[\\s\\p{Z}\\p{Cc}]+", "").toLowerCase(Locale.ROOT);
        // 기간을 고르지 않았으면 두 날짜를 쓰지 않는다
        int start = decade == null ? 2000 : decade;
        Page<WorkRow> found = works.findList(name, type, decade == null,
                LocalDate.of(start == 1990 ? 1800 : start, 1, 1),
                LocalDate.of(start + 9, 12, 31), sort, PageRequest.of(page - 1, PAGE_SIZE));
        return new WorkList(found.stream().map(row -> item(row.getWork(), row.getPlaceCount())).toList(),
                found.getTotalElements(), found.getTotalPages());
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
