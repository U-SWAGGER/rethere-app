package com.rethere.trip;

import com.rethere.place.Appearance;
import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import com.rethere.place.PlaceRepository.SceneRow;
import com.rethere.user.CurrentUser;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 여행 기록. 여행에 담은 곳 가운데 한 사람이 리뷰를 쓴 곳을 모은다. 일행마다 주소가 다르고, 링크가 있으면 로그인하지 않아도 본다.
 * 표를 따로 두지 않아서 리뷰를 고치거나 지우면 바로 바뀐다 (docs/04 규칙 6).
 */
@RestController
class TripLogController {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    /** 여행에서 나간 뒤 기록의 링크가 열려 있는 날 수 [결정, 2026-12-28]. */
    private static final int OPEN_DAYS = 3;

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final TripPlaces tripPlaces;
    private final TripCreator creator;
    private final CurrentUser currentUser;

    TripLogController(JdbcClient jdbc, PlaceRepository places, TripPlaces tripPlaces, TripCreator creator,
            CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.places = places;
        this.tripPlaces = tripPlaces;
        this.creator = creator;
        this.currentUser = currentUser;
    }

    /**
     * 누구나 보는 것이다. 정산, 메모, 다른 일행, 여행과 사용자의 번호, 다른 링크의 키를 넣지 않는다.
     * 일정은 비공개라서, 리뷰가 하나도 없으면 다른 사람에게는 title만 준다. copyable은 담아갈 촬영지가 있는지다.
     * mine은 쓴 사람에게만 준다.
     */
    record TripLog(String title, String nickname, LocalDate startDate, LocalDate endDate, boolean copyable,
            List<Entry> reviews, Mine mine) {
    }

    /** status와 tags의 값은 V22에 있다. "기타"에 적은 글은 관리자만 보므로 주지 않는다. then은 보고 온 작품의 장면이고 없으면 null이다. photos는 사진 번호다. */
    record Entry(Integer placeId, String name, String address, LocalDate visitedOn, int rating, String status,
            List<String> works, List<String> tags, String content, boolean edited, List<Integer> photos, Then then) {
    }

    record Then(Integer year, String text) {
    }

    /** waiting은 날짜가 지났는데 아직 리뷰를 쓰지 않은 곳이다. 날짜를 안 정한 곳은 여행이 끝나면 넣는다. */
    record Mine(int tripId, List<Waiting> waiting) {
    }

    record Waiting(Integer placeId, String name) {
    }

    private record Found(Integer id, String title, LocalDate startDate, LocalDate endDate, int days, Integer userId,
            String nickname, boolean joined) {
    }

    private record Row(Integer placeId, LocalDate visitedOn, int rating, String status, List<String> tags,
            Set<Integer> workIds, String content, boolean edited, List<Integer> photos) {
    }

    /** 없는 키, 모양이 틀린 키, 지운 여행의 키, 참여하지 않았거나 나간 지 3일이 지난 사람의 키는 모두 404다. */
    @GetMapping("/api/logs/{key}")
    TripLog get(@PathVariable String key) {
        Found trip = find(key);
        List<Row> rows = rows(trip);
        List<Entry> entries = entries(rows);
        // 나간 사람은 일정을 볼 수 없으므로 쓰지 않은 곳을 알려 주지 않는다
        Mine mine = currentUser.find().filter(u -> trip.joined() && u.getId().equals(trip.userId()))
                .map(u -> new Mine(trip.id(), waiting(trip, rows))).orElse(null);
        if (entries.isEmpty() && mine == null) {
            return new TripLog(trip.title(), null, null, null, false, List.of(), null);
        }
        return new TripLog(trip.title(), trip.nickname(), trip.startDate(), trip.endDate(),
                !copyable(trip, rows).isEmpty(), entries, mine);
    }

    /** 기록에 보이는 촬영지만 내 여행으로 복사한다. 일정에만 있는 곳은 비공개라 담기지 않는다. 담을 곳이 없으면 409다. */
    @PostMapping("/api/logs/{key}/copy")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public SharedTripController.Copied copy(@PathVariable String key,
            @RequestBody SharedTripController.CopyInput request) {
        Found trip = find(key);
        TripController.countDays(request.startDate(), null);
        List<Integer> items = copyable(trip, rows(trip));
        if (items.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "담을 수 있는 촬영지가 없다");
        }
        return new SharedTripController.Copied(
                creator.copy(trip.title(), request.startDate(), trip.days(), trip.id(), items));
    }

    private Found find(String key) {
        return jdbc.sql("""
                SELECT t.id, t.title, t.start_date, t.start_date + t.days - 1 AS end_date, t.days, m.user_id, u.nickname,
                       m.status = 'JOINED' AS joined
                FROM trip_members m JOIN trips t ON t.id = m.trip_id JOIN users u ON u.id = m.user_id
                WHERE m.record_key::text = ? AND t.deleted_at IS NULL
                    AND (m.status = 'JOINED' OR m.left_at > now() - make_interval(days => ?))
                """).params(key, OPEN_DAYS).query(Found.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /**
     * 이 여행의 리뷰. 일정에 담은 곳만이고 [결정, 2026-12-28], 이 여행에서 썼거나 여행 기간에 방문한 것이다.
     * 예전에 다녀와서 쓴 리뷰와 다른 여행에서 쓴 리뷰는 넣지 않는다. 먼저 방문한 것부터 준다.
     * 숨긴 장소와 위치를 공개하지 않는 장소의 리뷰는 뺀다. 글로 위치가 드러날 수 있다 (docs/11).
     */
    private List<Row> rows(Found trip) {
        List<Row> rows = jdbc.sql("""
                SELECT r.place_id, r.visited_on, r.rating, c.answer, r.content, r.updated_at,
                       ARRAY(SELECT tag FROM review_tags g WHERE g.review_id = r.id ORDER BY tag) AS tags,
                       ARRAY(SELECT work_id FROM review_works w WHERE w.review_id = r.id) AS work_ids,
                       ARRAY(SELECT id FROM review_photos h WHERE h.review_id = r.id ORDER BY id) AS photos
                FROM reviews r LEFT JOIN status_checks c ON c.review_id = r.id
                WHERE r.user_id = :user AND r.deleted_at IS NULL
                AND EXISTS (SELECT 1 FROM trip_places p WHERE p.trip_id = :trip AND p.place_id = r.place_id)
                AND (r.trip_id = :trip OR r.trip_id IS NULL AND r.visited_on BETWEEN :start AND :end)
                ORDER BY r.visited_on, r.id
                """).param("user", trip.userId()).param("trip", trip.id()).param("start", trip.startDate())
                .param("end", trip.endDate())
                .query((rs, n) -> new Row(rs.getInt("place_id"), rs.getObject("visited_on", LocalDate.class),
                        rs.getInt("rating"), rs.getString("answer"),
                        List.of((String[]) rs.getArray("tags").getArray()),
                        Set.copyOf(Arrays.asList((Integer[]) rs.getArray("work_ids").getArray())),
                        rs.getString("content"), rs.getObject("updated_at") != null,
                        List.of((Integer[]) rs.getArray("photos").getArray())))
                .list();
        Set<Integer> open = open(rows.stream().map(Row::placeId).toList()).keySet();
        return rows.stream().filter(r -> open.contains(r.placeId())).toList();
    }

    private Map<Integer, Place> open(Collection<Integer> ids) {
        return ids.isEmpty() ? Map.of() : places.findAllVisible(ids).stream().filter(Place::isLocationOpen)
                .collect(Collectors.toMap(Place::getId, Function.identity()));
    }

    private List<Entry> entries(List<Row> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = rows.stream().map(Row::placeId).distinct().toList();
        Map<Integer, Place> open = open(ids);
        // 쓴 뒤에 숨긴 촬영 사실의 작품은 여기에 없다
        List<Appearance> appearances = places.findAppearancesIn(ids);
        Map<Integer, String> scenes = appearances.isEmpty() ? Map.of()
                : places.findScenes(appearances.stream().map(Appearance::getId).toList()).stream()
                        .collect(Collectors.toMap(SceneRow::getAppearanceId, SceneRow::getDescription, (a, b) -> a));
        return rows.stream().map(r -> {
            Place p = open.get(r.placeId());
            List<Appearance> seen = appearances.stream().filter(
                    a -> a.getPlace().getId().equals(r.placeId()) && r.workIds().contains(a.getWork().getId())).toList();
            Then then = seen.stream().filter(a -> scenes.containsKey(a.getId())).findFirst()
                    .map(a -> new Then(a.getWork().getYear(), scenes.get(a.getId()))).orElse(null);
            return new Entry(p.getId(), p.getName(), p.getAddress(), r.visitedOn(), r.rating(), r.status(),
                    seen.stream().map(a -> a.getWork().getTitle()).toList(), r.tags(), r.content(), r.edited(), r.photos(), then);
        }).toList();
    }

    /** 없어진 곳은 다시 갈 수 없으므로 리뷰를 부탁하지 않는다. */
    private List<Waiting> waiting(Found trip, List<Row> rows) {
        LocalDate today = LocalDate.now(KOREA);
        Set<Integer> written = written(rows);
        List<Integer> ids = tripPlaces.of(trip.id()).stream().filter(TripPlaces.Item::isCopyable)
                .filter(i -> (i.date() == null ? trip.endDate() : i.date()).isBefore(today))
                .map(TripPlaces.Item::placeId).filter(id -> !written.contains(id)).distinct().toList();
        Map<Integer, Place> open = open(ids);
        return ids.stream().filter(open::containsKey).map(id -> new Waiting(id, open.get(id).getName())).toList();
    }

    private List<Integer> copyable(Found trip, List<Row> rows) {
        Set<Integer> written = written(rows);
        return tripPlaces.of(trip.id()).stream().filter(i -> i.isCopyable() && written.contains(i.placeId()))
                .map(TripPlaces.Item::id).toList();
    }

    private static Set<Integer> written(List<Row> rows) {
        return rows.stream().map(Row::placeId).collect(Collectors.toSet());
    }
}
