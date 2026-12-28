package com.rethere.review;

import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import com.rethere.trip.TripAccess;
import com.rethere.user.CurrentUser;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 방문 리뷰 쓰기 (docs/03).
 *
 * <p>요청을 Map으로 받는다. record로 받으면 별점 4.5가 4로 바뀌어 저장된다.
 */
@RestController
class ReviewController {

    static final int CONTENT_MAX = 500;
    static final int NOTE_MAX = 50;

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final Set<String> TAGS = Set.of("EASY_TO_FIND", "EASY_PARKING", "GOOD_PHOTOS", "GOOD_MOOD");
    private static final Set<String> ANSWERS = Set.of("SAME", "CHANGED", "GONE", "WRONG_LOCATION", "OTHER");

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final TripAccess trips;
    private final CurrentUser currentUser;
    private final LastChecked lastChecked;

    ReviewController(JdbcClient jdbc, PlaceRepository places, TripAccess trips, CurrentUser currentUser,
            LastChecked lastChecked) {
        this.jdbc = jdbc;
        this.places = places;
        this.trips = trips;
        this.currentUser = currentUser;
        this.lastChecked = lastChecked;
    }

    record Created(int id) {
    }

    /**
     * 꼭 보내는 것은 placeId, visitedOn("2027-01-14"), rating(1~5), status(ANSWERS 가운데 하나)와 작품이다.
     * 작품은 workIds나 noWork(true) 가운데 하나만 보낸다. status가 OTHER면 statusNote도 꼭 보낸다.
     * tags, content, tripId는 빼도 된다.
     *
     * <p>볼 수 없는 장소나 여행은 404, 위치를 공개하지 않는 장소는 409, 잘못된 값은 400이다.
     */
    @PostMapping("/api/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Created create(@RequestBody Map<String, Object> body) {
        LocalDate visitedOn = visitedOn(body.get("visitedOn"));
        if (!(body.get("rating") instanceof Integer rating) || rating < 1 || rating > 5) {
            throw bad("만족도는 1부터 5까지의 정수다");
        }
        if (!(body.get("status") instanceof String status) || !ANSWERS.contains(status)) {
            throw bad("현장 상태를 하나 고른다");
        }
        String note = text(body.get("statusNote"), NOTE_MAX, false, "기타는 한 줄에 50자까지다");
        if (status.equals("OTHER") != (note != null)) {
            throw bad("기타를 골랐을 때만 한 줄을 꼭 적는다");
        }
        Set<String> tags = distinct(body.get("tags"), String.class, "항목별 평가가 잘못됐다");
        if (!TAGS.containsAll(tags)) {
            throw bad("없는 항목별 평가다");
        }
        String content = text(body.get("content"), CONTENT_MAX, true, "글은 500자까지다");
        Set<Integer> workIds = distinct(body.get("workIds"), Integer.class, "보고 온 작품은 작품 번호의 목록이다");
        boolean noWork = Boolean.TRUE.equals(body.get("noWork"));
        if (noWork != workIds.isEmpty()) {
            throw bad("보고 온 작품을 고르거나, 작품은 안 봤다고 고른다");
        }

        int placeId = number(body.get("placeId"), "장소를 고른다");
        Place place = places.findVisible(placeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        // 글로 위치가 드러날 수 있다 (docs/11)
        if (!place.isLocationOpen()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "리뷰를 받지 않는 장소다");
        }
        if (!places.findAppearances(placeId).stream().map(a -> a.getWork().getId()).collect(Collectors.toSet())
                .containsAll(workIds)) {
            throw bad("이 장소에서 찍은 작품만 고를 수 있다");
        }
        Integer tripId = body.get("tripId") == null ? null : number(body.get("tripId"), "여행은 여행 번호다");
        if (tripId != null) {
            trips.requireMember(tripId);
        }

        int id = jdbc.sql("""
                INSERT INTO reviews (user_id, place_id, trip_id, visited_on, rating, content, no_work)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                """).params(currentUser.get().getId(), placeId, tripId, visitedOn, rating, content, noWork)
                .query(Integer.class).single();
        for (int workId : workIds) {
            jdbc.sql("INSERT INTO review_works (review_id, work_id) VALUES (?, ?)").params(id, workId).update();
        }
        for (String tag : tags) {
            jdbc.sql("INSERT INTO review_tags (review_id, tag) VALUES (?, ?)").params(id, tag).update();
        }
        // "그대로예요"만 바로 반영한다. 나머지는 관리자가 확인한다 (#55)
        boolean applied = status.equals("SAME");
        jdbc.sql("""
                INSERT INTO status_checks (place_id, checked_on, answer, note, source, review_id, applied)
                VALUES (?, ?, ?, ?, 'REVIEW', ?, ?)
                """).params(placeId, visitedOn, status, note, id, applied).update();
        if (applied) {
            lastChecked.refresh(placeId);
        }
        return new Created(id);
    }

    /** 오늘은 한국 날짜다. 서버의 시간대가 달라도 아침에 쓴 리뷰를 막지 않는다. */
    private static LocalDate visitedOn(Object value) {
        try {
            LocalDate date = LocalDate.parse((String) value);
            if (date.getYear() >= 1900 && !date.isAfter(LocalDate.now(KOREA))) {
                return date;
            }
        } catch (ClassCastException | NullPointerException | DateTimeParseException e) {
            // 아래에서 400을 준다
        }
        throw bad("방문 날짜는 2027-01-14 모양이고 오늘까지만 고를 수 있다");
    }

    private static int number(Object value, String message) {
        if (value instanceof Integer number) {
            return number;
        }
        throw bad(message);
    }

    /** 없으면 빈 묶음이고, 같은 것을 두 번 보내면 하나로 본다. */
    private static <T> Set<T> distinct(Object value, Class<T> type, String message) {
        Collection<?> items = value == null ? List.of() : value instanceof List<?> list ? list : null;
        if (items == null || !items.stream().allMatch(type::isInstance)) {
            throw bad(message);
        }
        return items.stream().map(type::cast).collect(Collectors.toSet());
    }

    /** 앞뒤 공백을 뺀 글. 보이는 글자가 없으면 null이다. 줄바꿈은 lines일 때만 받는다. */
    private static String text(Object value, int max, boolean lines, String message) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof String input)) {
            throw bad(message);
        }
        String text = input.replace("\r\n", "\n").replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        // \p{Cs}는 짝이 없는 이모지 반쪽이다. DB에 넣을 수 없다
        if ((lines ? text.replace("\n", "") : text).matches("(?s).*[\\p{Cc}\\p{Cs}].*") || text.length() > max) {
            throw bad(message);
        }
        return text.matches("[\\s\\p{Z}\\p{Cf}]*") ? null : text;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
