package com.rethere.place;

import com.rethere.place.PlaceRepository.SceneRow;
import com.rethere.place.PlaceRepository.SourceRow;
import com.rethere.work.Work;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class PlaceController {

    private static final int NEARBY_METERS = 30_000;
    private static final int NEARBY_COUNT = 3;

    private final PlaceRepository places;

    PlaceController(PlaceRepository places) {
        this.places = places;
    }

    /**
     * locationOpen이 거짓이면 이름, 유형, 안내, 동까지의 주소, 현재 상태, 작품 이름만 있고 나머지는 null이거나 비어 있다.
     * closedDays가 null이면 "휴무일 정보 없음"이다. checked는 확인 아이콘을 붙이는지다.
     */
    record PlaceDetail(Integer id, String name, String type, String notice, String address, boolean addressOld,
            boolean gone, Place.VisitState visitState, boolean addable, boolean locationOpen, boolean checked, BigDecimal latitude, BigDecimal longitude,
            List<String> aliases, Status status, ClosedDays closedDays, List<PlaceWork> works) {
    }

    /** 모르는 값은 "모름"이다. lastCheckedOn이 null이면 확인한 날이 없다. */
    record Status(String existence, String access, String business, LocalDate lastCheckedOn) {
    }

    record ClosedDays(String days, String checked) {
    }

    /** scenes는 다듬은 장면 설명이다. */
    record PlaceWork(Integer id, String title, String type, Integer year, String notice,
            List<String> scenes, List<Source> sources) {
    }

    /** 근거 자료. 유형, 날짜, 링크만 준다. publishedOn은 연도나 달까지만 있을 수 있고 모르면 null이다. */
    record Source(String type, String publishedOn, String url) {
    }

    record NearbyList(List<NearbyPlace> items) {
    }

    /** distanceMeters는 직선거리다. */
    record NearbyPlace(Integer id, String name, Place.VisitState visitState, String access, int distanceMeters) {
    }

    @GetMapping("/api/places/{id}")
    PlaceDetail detail(@PathVariable Integer id) {
        // 숨긴 장소인지 없는 번호인지 알 수 없게 이유를 적지 않는다
        Place place = places.findVisible(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean open = place.isLocationOpen();
        return new PlaceDetail(place.getId(), place.getName(), place.getPlaceType(), place.getNotice(),
                place.getAddress(), place.isAddressOld(), place.isGone(), place.getVisitState(), place.isAddable(), open, place.isChecked(),
                place.getLatitude(), place.getLongitude(), open ? places.findAliases(id) : List.of(),
                status(place),
                place.getClosedDays() == null ? null
                        : new ClosedDays(place.getClosedDays(), place.getClosedDaysChecked()),
                works(id, open));
    }

    /** 30km 안에서 가까운 순서로 3곳. 위치를 공개하지 않는 장소면 비어 있다. 거리로 위치를 짐작할 수 있다. */
    @GetMapping("/api/places/{id}/nearby")
    NearbyList nearby(@PathVariable Integer id) {
        Place place = places.findVisible(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (place.getLatitude() == null || place.getLongitude() == null) {
            return new NearbyList(List.of());
        }
        double latitude = place.getLatitude().doubleValue();
        double longitude = place.getLongitude().doubleValue();
        // 위도 1도는 약 111km다. 조금 넓게 찾고 아래에서 거리로 거른다
        double height = NEARBY_METERS / 110_000.0;
        double width = height / Math.cos(Math.toRadians(Math.abs(latitude) + height));
        return new NearbyList(places.findAround(id, Place.VisitState.GONE, latitude - height, longitude - width,
                        latitude + height, longitude + width).stream()
                .map(p -> new NearbyPlace(p.getId(), p.getName(), p.getVisitState(), p.getAccess(),
                        meters(latitude, longitude, p.getLatitude().doubleValue(), p.getLongitude().doubleValue())))
                .filter(p -> p.distanceMeters() <= NEARBY_METERS)
                .sorted(Comparator.comparingInt(NearbyPlace::distanceMeters).thenComparing(NearbyPlace::id))
                .limit(NEARBY_COUNT).toList());
    }

    /** 두 곳의 직선거리. 하버사인 공식이다. */
    static int meters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.sin(Math.toRadians(lat2 - lat1) / 2);
        double dLng = Math.sin(Math.toRadians(lng2 - lng1) / 2);
        double h = dLat * dLat + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * dLng * dLng;
        return (int) Math.round(2 * 6_371_000 * Math.asin(Math.sqrt(h)));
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
                    .map(w -> new PlaceWork(w.getId(), w.getTitle(), null, null, null, List.of(), List.of()))
                    .toList();
        }
        List<Integer> ids = appearances.stream().map(Appearance::getId).toList();
        List<SceneRow> scenes = places.findScenes(ids);
        List<SourceRow> sources = places.findSources(ids);
        return appearances.stream().map(a -> {
            Work w = a.getWork();
            return new PlaceWork(w.getId(), w.getTitle(), w.getType(), w.getYear(), a.getNotice(),
                    scenes.stream().filter(s -> s.getAppearanceId().equals(a.getId()))
                            .map(SceneRow::getDescription).toList(),
                    sources.stream().filter(s -> s.getAppearanceId().equals(a.getId()))
                            .map(s -> new Source(s.getType(), s.getPublishedOn(), s.getUrl())).toList());
        }).toList();
    }
}
