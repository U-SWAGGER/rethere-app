package com.rethere.place;

import com.rethere.place.Place.VisitState;
import com.rethere.place.PlaceRepository.AliasRow;
import com.rethere.work.Work;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 장소 목록. 지도의 목록과 핀이 이 답 하나를 함께 쓴다. */
@RestController
class PlaceListController {

    // 핀 하나에 보여주는 작품 수 [결정]
    private static final int WORKS_PER_PLACE = 5;

    private final PlaceRepository places;

    PlaceListController(PlaceRepository places) {
        this.places = places;
    }

    /** 갈 수 없는 곳은 불가, 통제, 사유지, 없어진 촬영지다. */
    enum State {
        OPEN(VisitState.OPEN), WAITING(VisitState.WAITING), CLOSED(VisitState.BLOCKED, VisitState.GONE);

        private final Set<VisitState> states;

        State(VisitState... states) {
            this.states = Set.of(states);
        }

        boolean has(PlaceItem item) {
            return states.contains(item.visitState);
        }
    }

    /**
     * counts는 상태를 빼고 나머지 조건에 맞는 수다. regions는 장소가 있는 지역 전부다.
     * work는 workId의 작품이고, 고르지 않았거나 보여줄 촬영지가 없으면 null이다.
     */
    record PlaceList(List<PlaceItem> items, Map<State, Long> counts, List<String> regions, PlaceWork work) {
    }

    /**
     * 위치를 공개하지 않는 장소는 좌표가 null이고 핀이 없다. lastCheckedOn이 null이면 "확인 중"이다.
     * works는 5편까지이고 workCount는 모두 센 수다.
     */
    record PlaceItem(Integer placeId, String name, String address, BigDecimal latitude, BigDecimal longitude,
            VisitState visitState, String access, LocalDate lastCheckedOn, List<PlaceWork> works, int workCount) {
    }

    record PlaceWork(Integer id, String title) {
    }

    /**
     * q는 장소 이름, 별칭, 주소, 지역, 작품 이름의 일부이고 띄어쓰기를 보지 않는다. region은 "서울"처럼 짧은 이름이다.
     * 많이 찾는 작품의 장소부터 준다. 나누지 않고 한 번에 준다. 수천 곳이 되면 나누어야 한다.
     */
    @GetMapping("/api/places")
    PlaceList list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String region,
            @RequestParam(required = false) State state, @RequestParam(required = false) Integer workId) {
        if (q.length() > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "찾는 말이 너무 깁니다");
        }
        String word = squash(q);
        Collection<List<Appearance>> all = places.findAllAppearances().stream()
                .collect(Collectors.groupingBy(a -> a.getPlace().getId(), LinkedHashMap::new, Collectors.toList()))
                .values();
        Map<Integer, List<String>> aliases = word.isEmpty() ? Map.of() : places.findAllAliases().stream().collect(
                Collectors.groupingBy(AliasRow::getPlaceId, Collectors.mapping(AliasRow::getAlias, Collectors.toList())));

        List<PlaceItem> found = all.stream()
                .filter(films -> region.isEmpty() || region.equals(Regions.of(place(films).getAddress())))
                .filter(films -> workId == null || films.stream().anyMatch(a -> a.getWork().getId().equals(workId)))
                .filter(films -> word.isEmpty()
                        || matches(films, aliases.getOrDefault(place(films).getId(), List.of()), word))
                .map(films -> item(films, workId)).toList();

        Map<State, Long> counts = new LinkedHashMap<>();
        for (State each : State.values()) {
            counts.put(each, found.stream().filter(each::has).count());
        }
        PlaceWork work = all.stream().flatMap(List::stream).map(Appearance::getWork)
                .filter(w -> w.getId().equals(workId)).findFirst().map(PlaceListController::work).orElse(null);
        return new PlaceList(found.stream().filter(p -> state == null || state.has(p)).toList(), counts,
                Regions.inOrder(all.stream().map(films -> Regions.of(place(films).getAddress())).toList()), work);
    }

    private static Place place(List<Appearance> films) {
        return films.getFirst().getPlace();
    }

    // 공개하지 않는 주소는 getAddress가 null로 주므로 찾기에도 걸리지 않는다
    private static boolean matches(List<Appearance> films, List<String> aliases, String word) {
        Place p = place(films);
        return Stream.of(Stream.of(p.getName(), p.getAddress(), Regions.of(p.getAddress())), aliases.stream(),
                        films.stream().map(a -> a.getWork().getTitle()))
                .flatMap(s -> s).filter(Objects::nonNull).anyMatch(text -> squash(text).contains(word));
    }

    private static String squash(String text) {
        return text.replaceAll("[\\s\\p{Z}\\p{Cc}]+", "").toLowerCase(Locale.ROOT);
    }

    private static PlaceItem item(List<Appearance> films, Integer workId) {
        Place p = place(films);
        // 조회한 순서를 지키면서 보던 작품만 앞으로 옮긴다
        List<PlaceWork> works = films.stream().map(Appearance::getWork)
                .sorted(Comparator.comparing(w -> !w.getId().equals(workId)))
                .limit(WORKS_PER_PLACE).map(PlaceListController::work).toList();
        return new PlaceItem(p.getId(), p.getName(), p.getAddress(), p.getLatitude(), p.getLongitude(),
                p.getVisitState(), p.getAccess(), p.getLastCheckedOn(), works, films.size());
    }

    private static PlaceWork work(Work w) {
        return new PlaceWork(w.getId(), w.getTitle());
    }
}
