package com.rethere.place;

import com.rethere.place.Place.VisitState;
import com.rethere.work.Work;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 작품과 장소를 이름으로 찾는다. 장소는 지도의 목록과 같은 규칙으로 맞춰 본다. */
@RestController
class SearchController {

    private final PlaceRepository places;

    SearchController(PlaceRepository places) {
        this.places = places;
    }

    record SearchResult(List<SearchWork> works, List<SearchPlace> places) {
    }

    /** 작품 목록(GET /api/works)의 한 줄과 같은 모양이다. placeCount는 보여도 되는 촬영지만 센다. */
    record SearchWork(Integer id, String title, String type, Integer year, int placeCount) {
    }

    /**
     * 위치를 공개하지 않는 장소는 허용 목록의 값만 있다. 찾기 화면에는 지도가 없어서 좌표는 주지 않는다.
     * works는 자르지 않고 모두 준다 (docs/11). lastCheckedOn이 null이면 확인한 날이 없다.
     */
    record SearchPlace(Integer placeId, String name, String address, VisitState visitState, String access,
            LocalDate lastCheckedOn, List<PlaceWork> works) {
    }

    record PlaceWork(Integer id, String title) {
    }

    /**
     * 작품은 이름이 맞은 것과, 이름·별칭·주소·지역이 맞은 장소에서 찍은 것을 준다. 이름이 맞은 작품이 앞이다.
     * 장소는 그 자체가 맞은 곳과, 이름이 맞은 작품을 찍은 곳을 준다. 둘 다 많이 찾는 작품의 것부터다.
     * 띄어쓰기를 보지 않는다. 나누지 않고 한 번에 준다. 수천 곳이 되면 나누어야 한다.
     */
    @GetMapping("/api/search")
    SearchResult search(@RequestParam(defaultValue = "") String q) {
        if (q.length() > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "찾는 말이 너무 깁니다");
        }
        String word = PlaceText.squash(q);
        if (word.isEmpty()) {
            return new SearchResult(List.of(), List.of());
        }
        // 숨긴 장소와 숨긴 촬영 사실은 여기서부터 없다
        List<Appearance> all = places.findAllAppearances();
        Map<Integer, List<String>> aliases = PlaceText.aliases(places.findAllAliases());
        Set<Integer> hitPlaces = all.stream().map(Appearance::getPlace).distinct()
                .filter(p -> PlaceText.matches(p, aliases.getOrDefault(p.getId(), List.of()), word))
                .map(Place::getId).collect(Collectors.toSet());
        Set<Integer> hitWorks = all.stream().map(Appearance::getWork).distinct()
                .filter(w -> PlaceText.squash(w.getTitle()).contains(word)).map(Work::getId)
                .collect(Collectors.toSet());

        List<SearchWork> works = group(all, a -> a.getWork().getId()).values().stream()
                .filter(films -> hitWorks.contains(work(films).getId())
                        || films.stream().anyMatch(a -> hitPlaces.contains(a.getPlace().getId())))
                .sorted(Comparator.comparing(films -> !hitWorks.contains(work(films).getId())))
                .map(films -> new SearchWork(work(films).getId(), work(films).getTitle(), work(films).getType(),
                        work(films).getYear(), films.size()))
                .toList();
        List<SearchPlace> found = group(all, a -> a.getPlace().getId()).values().stream()
                .filter(films -> hitPlaces.contains(films.getFirst().getPlace().getId())
                        || films.stream().anyMatch(a -> hitWorks.contains(a.getWork().getId())))
                .map(films -> place(films, hitWorks)).toList();
        return new SearchResult(works, found);
    }

    // 조회한 순서(많이 찾는 작품부터)를 지킨다
    private static Map<Integer, List<Appearance>> group(List<Appearance> all,
            Function<Appearance, Integer> key) {
        return all.stream().collect(Collectors.groupingBy(key, LinkedHashMap::new, Collectors.toList()));
    }

    private static Work work(List<Appearance> films) {
        return films.getFirst().getWork();
    }

    private static SearchPlace place(List<Appearance> films, Set<Integer> hitWorks) {
        Place p = films.getFirst().getPlace();
        // 찾은 작품을 앞으로 옮긴다
        List<PlaceWork> works = films.stream().map(Appearance::getWork)
                .sorted(Comparator.comparing(w -> !hitWorks.contains(w.getId())))
                .map(w -> new PlaceWork(w.getId(), w.getTitle())).toList();
        return new SearchPlace(p.getId(), p.getName(), p.getAddress(), p.getVisitState(), p.getAccess(),
                p.getLastCheckedOn(), works);
    }
}
