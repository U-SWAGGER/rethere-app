package com.rethere.place;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class PinController {

    // 핀 하나에 보여주는 작품 수 [결정]
    private static final int WORKS_PER_PIN = 5;

    private final PlaceRepository places;

    PinController(PlaceRepository places) {
        this.places = places;
    }

    record PinList(List<Pin> items) {
    }

    /** 장소마다 하나다. lastCheckedOn이 null이면 "확인 중"이다. */
    record Pin(Integer placeId, String name, String address, BigDecimal latitude, BigDecimal longitude,
            Place.VisitState visitState, String access, LocalDate lastCheckedOn, List<PinWork> works) {
    }

    record PinWork(Integer id, String title) {
    }

    /** 지도에 보이는 범위의 핀. workId는 보던 작품이고, 핀의 맨 앞에 둔다. 다른 작품을 빼지는 않는다. */
    @GetMapping("/api/map/pins")
    PinList pins(@RequestParam double south, @RequestParam double west, @RequestParam double north,
            @RequestParam double east, @RequestParam(required = false) Integer workId) {
        // NaN도 여기서 걸린다
        if (!(-90 <= south && south <= north && north <= 90 && -180 <= west && west <= east && east <= 180)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "지도의 범위가 올바르지 않습니다");
        }
        return new PinList(places.findPins(south, west, north, east).stream()
                .collect(Collectors.groupingBy(a -> a.getPlace().getId(), LinkedHashMap::new, Collectors.toList()))
                .values().stream().map(films -> pin(films, workId)).toList());
    }

    private static Pin pin(List<Appearance> films, Integer workId) {
        Place p = films.getFirst().getPlace();
        // 조회한 순서를 지키면서 보던 작품만 앞으로 옮긴다
        List<PinWork> works = films.stream().map(Appearance::getWork)
                .sorted(Comparator.comparing(w -> !w.getId().equals(workId)))
                .limit(WORKS_PER_PIN).map(w -> new PinWork(w.getId(), w.getTitle())).toList();
        return new Pin(p.getId(), p.getName(), p.getAddress(), p.getLatitude(), p.getLongitude(),
                p.getVisitState(), p.getAccess(), p.getLastCheckedOn(), works);
    }
}
