package com.rethere.review.domain.model;

import com.rethere.global.domain.DomainRuleViolationException;
import com.rethere.global.domain.InvalidValueException;
import com.rethere.global.domain.LimitExceededException;
import java.util.Map;
import java.util.Set;

/**
 * 리뷰 신고나 장소의 정보 고치기 요청. reviewId와 placeId 가운데 하나만 있다. 적어 두기만 하고 리뷰나 장소는 바꾸지 않는다.
 *
 * @param note 고치기 요청에만 적는다. 없으면 null이다
 * @param status WAITING, ACCEPTED, REJECTED 가운데 하나
 */
public record Report(Integer reviewId, Integer placeId, String reason, String note, String status) {

    /** 한 사람이 24시간 동안 보낼 수 있는 수. 신고와 요청을 함께 센다. */
    public static final int DAILY_MAX = 10;
    static final int NOTE_MAX = 200;

    private static final String WAITING = "WAITING";
    private static final Set<String> REVIEW_REASONS = Set.of("NOT_VISITED", "FACE", "AD", "OTHER");
    private static final Set<String> PLACE_REASONS =
            Set.of("GONE", "NO_ENTRY", "WRONG_LOCATION", "WRONG_CLOSED_DAYS", "WRONG_WORK");

    public static Report write(Map<String, Object> values) {
        boolean forReview = values.containsKey("reviewId");
        if (forReview == values.containsKey("placeId")) {
            throw new InvalidValueException("리뷰나 장소 가운데 하나만 보낸다");
        }
        if (!(values.get("reason") instanceof String reason)
                || !(forReview ? REVIEW_REASONS : PLACE_REASONS).contains(reason)) {
            throw new InvalidValueException("이유를 하나 고른다");
        }
        String note = Values.text(values.get("note"), NOTE_MAX, true, "글은 200자까지다");
        if (!forReview) {
            return new Report(null, Values.number(values.get("placeId"), "장소를 고른다"), reason, note, WAITING);
        }
        if (note != null) {
            throw new InvalidValueException("리뷰 신고에는 글을 적지 않는다");
        }
        return new Report(Values.number(values.get("reviewId"), "리뷰를 고른다"), null, reason, null, WAITING);
    }

    /** @param sent 지난 24시간 동안 보낸 수 */
    public static void requireRoom(int sent) {
        if (sent >= DAILY_MAX) {
            throw new LimitExceededException("하루에 보낼 수 있는 수를 넘었다");
        }
    }

    public boolean forReview() {
        return reviewId != null;
    }

    /** @param reviewDeleted 신고한 리뷰를 그사이 지웠는가. 고치기 요청이면 늘 거짓이다 */
    public void requireWaiting(boolean reviewDeleted) {
        if (!WAITING.equals(status) || reviewDeleted) {
            throw new DomainRuleViolationException("처리할 것이 없다");
        }
    }
}
