package com.rethere.review.domain.model;

import com.rethere.global.domain.DomainRuleViolationException;
import com.rethere.global.domain.InvalidValueException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/** 방문 리뷰 하나. 장소와 여행은 쓴 뒤에 바꾸지 않는다. 현장 상태는 {@link StatusCheck}에 있다. */
public class Review {

    static final int PHOTO_MAX = 4;

    private final Integer id;
    private final int userId;
    private final int placeId;
    private final Integer tripId;
    private LocalDate visitedOn;
    private int rating;
    private String content;
    private boolean noWork;
    private Set<Integer> workIds;
    private Set<String> tags;
    private Instant updatedAt;
    private Instant deletedAt;

    private Review(Integer id, int userId, int placeId, Integer tripId) {
        this.id = id;
        this.userId = userId;
        this.placeId = placeId;
        this.tripId = tripId;
    }

    /** 새로 쓴다. 번호는 저장할 때 생긴다. */
    public static Review write(int userId, int placeId, Integer tripId, ReviewInput input) {
        var review = new Review(null, userId, placeId, tripId);
        review.apply(input);
        review.workIds = Set.copyOf(input.workIds());
        return review;
    }

    /** 저장된 것을 되살린다. */
    public static Review restore(int id, int userId, int placeId, Integer tripId, LocalDate visitedOn, int rating,
            String content, boolean noWork, Set<Integer> workIds, Set<String> tags, Instant updatedAt, Instant deletedAt) {
        var review = new Review(id, userId, placeId, tripId);
        review.visitedOn = visitedOn;
        review.rating = rating;
        review.content = content;
        review.noWork = noWork;
        review.workIds = Set.copyOf(workIds);
        review.tags = Set.copyOf(tags);
        review.updatedAt = updatedAt;
        review.deletedAt = deletedAt;
        return review;
    }

    /**
     * 쓸 때와 같은 값을 모두 받아 바꾼다.
     *
     * @param selectable 지금 고를 수 있는 작품. 고른 뒤에 숨긴 작품은 화면에 없어서 다시 고를 수 없다. 모르게 지우지 않고 남긴다
     */
    public void change(ReviewInput input, Set<Integer> selectable, Instant now) {
        apply(input);
        var works = new HashSet<Integer>(input.workIds());
        if (!input.noWork()) {
            workIds.stream().filter(work -> !selectable.contains(work)).forEach(works::add);
        }
        workIds = Set.copyOf(works);
        updatedAt = now;
    }

    private void apply(ReviewInput input) {
        visitedOn = input.visitedOn();
        rating = input.rating();
        content = input.content();
        noWork = input.noWork();
        tags = Set.copyOf(input.tags());
    }

    /** 내가 쓴 리뷰는 신고하지 못한다. */
    public void requireReportableBy(int reporterId) {
        if (userId == reporterId) {
            throw new InvalidValueException("내가 쓴 리뷰다");
        }
    }

    /** @param count 지금 붙어 있는 사진의 수 */
    public static void requirePhotoRoom(int count) {
        if (count >= PHOTO_MAX) {
            throw new DomainRuleViolationException("사진은 " + PHOTO_MAX + "장까지다");
        }
    }

    public Integer id() {
        return id;
    }

    public int userId() {
        return userId;
    }

    public int placeId() {
        return placeId;
    }

    public Integer tripId() {
        return tripId;
    }

    public LocalDate visitedOn() {
        return visitedOn;
    }

    public int rating() {
        return rating;
    }

    public String content() {
        return content;
    }

    /** "작품은 안 봤어요". 참이면 workIds가 비어 있다. */
    public boolean noWork() {
        return noWork;
    }

    public Set<Integer> workIds() {
        return workIds;
    }

    public Set<String> tags() {
        return tags;
    }

    /** 고친 적이 없으면 null이다. */
    public Instant updatedAt() {
        return updatedAt;
    }

    /** 지우지 않았으면 null이다. */
    public Instant deletedAt() {
        return deletedAt;
    }

    public boolean deleted() {
        return deletedAt != null;
    }
}
