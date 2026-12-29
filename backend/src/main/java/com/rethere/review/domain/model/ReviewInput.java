package com.rethere.review.domain.model;

import com.rethere.global.domain.InvalidValueException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Set;

/**
 * 리뷰에 적는 값의 규칙 (docs/03). 쓸 때와 고칠 때가 같다.
 *
 * <p>값을 Map으로 받는다. 형식을 정해 받으면 별점 4.5가 4로 바뀌어 저장된다.
 *
 * @param answer 현장 상태. 값은 V22에 있다
 * @param note 현장 상태가 "기타"일 때만 있는 한 줄
 */
public record ReviewInput(LocalDate visitedOn, int rating, String answer, String note, Set<String> tags, String content,
        Set<Integer> workIds, boolean noWork) {

    static final int CONTENT_MAX = 500;
    static final int NOTE_MAX = 50;

    private static final Set<String> TAGS = Set.of("EASY_TO_FIND", "EASY_PARKING", "GOOD_PHOTOS", "GOOD_MOOD");
    private static final Set<String> ANSWERS = Set.of("SAME", "CHANGED", "GONE", "WRONG_LOCATION", "OTHER");

    /** @param today 한국의 오늘. 방문 날짜는 오늘까지만 고를 수 있다 */
    public static ReviewInput read(Map<String, Object> values, LocalDate today) {
        LocalDate visitedOn = visitedOn(values.get("visitedOn"), today);
        if (!(values.get("rating") instanceof Integer rating) || rating < 1 || rating > 5) {
            throw new InvalidValueException("만족도는 1부터 5까지의 정수다");
        }
        if (!(values.get("status") instanceof String answer) || !ANSWERS.contains(answer)) {
            throw new InvalidValueException("현장 상태를 하나 고른다");
        }
        String note = Values.text(values.get("statusNote"), NOTE_MAX, false, "기타는 한 줄에 50자까지다");
        if (answer.equals("OTHER") != (note != null)) {
            throw new InvalidValueException("기타를 골랐을 때만 한 줄을 꼭 적는다");
        }
        Set<String> tags = Values.distinct(values.get("tags"), String.class, "항목별 평가가 잘못됐다");
        if (!TAGS.containsAll(tags)) {
            throw new InvalidValueException("없는 항목별 평가다");
        }
        String content = Values.text(values.get("content"), CONTENT_MAX, true, "글은 500자까지다");
        Set<Integer> workIds = Values.distinct(values.get("workIds"), Integer.class, "보고 온 작품은 작품 번호의 목록이다");
        boolean noWork = Boolean.TRUE.equals(values.get("noWork"));
        if (noWork != workIds.isEmpty()) {
            throw new InvalidValueException("보고 온 작품을 고르거나, 작품은 안 봤다고 고른다");
        }
        return new ReviewInput(visitedOn, rating, answer, note, tags, content, workIds, noWork);
    }

    /** 쓸 때만 받는다. */
    public static int placeId(Map<String, Object> values) {
        return Values.number(values.get("placeId"), "장소를 고른다");
    }

    /** 쓸 때만 받는다. 여행에 붙이지 않으면 null이다. */
    public static Integer tripId(Map<String, Object> values) {
        return values.get("tripId") == null ? null : Values.number(values.get("tripId"), "여행은 여행 번호다");
    }

    private static LocalDate visitedOn(Object value, LocalDate today) {
        try {
            LocalDate date = LocalDate.parse((String) value);
            if (date.getYear() >= 1900 && !date.isAfter(today)) {
                return date;
            }
        } catch (ClassCastException | NullPointerException | DateTimeParseException e) {
            // 아래에서 틀린 값으로 알린다
        }
        throw new InvalidValueException("방문 날짜는 2027-01-14 모양이고 오늘까지만 고를 수 있다");
    }
}
