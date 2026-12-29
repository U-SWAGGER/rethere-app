package com.rethere.review.domain.model;

import java.time.LocalDate;
import java.util.Objects;

/** 확인 기록. 다녀온 사람이 답한 현장 상태다. 리뷰를 지워도 남는다 (docs/04 규칙 2). */
public class StatusCheck {

    private static final String SAME = "SAME";

    private final Integer id;
    private final int placeId;
    private final int reviewId;
    private LocalDate checkedOn;
    private String answer;
    private String note;
    private boolean applied;
    private boolean handled;

    private StatusCheck(Integer id, int placeId, int reviewId) {
        this.id = id;
        this.placeId = placeId;
        this.reviewId = reviewId;
    }

    /** 리뷰를 쓴 날이 아니라 방문한 날로 남긴다. "그대로예요"만 바로 반영하고, 나머지는 관리자가 확인한다 (#55). */
    public static StatusCheck write(int placeId, int reviewId, ReviewInput input) {
        var check = new StatusCheck(null, placeId, reviewId);
        check.answer(input);
        return check;
    }

    /** 저장된 것을 되살린다. */
    public static StatusCheck restore(int id, int placeId, int reviewId, LocalDate checkedOn, String answer, String note,
            boolean applied, boolean handled) {
        var check = new StatusCheck(id, placeId, reviewId);
        check.checkedOn = checkedOn;
        check.answer = answer;
        check.note = note;
        check.applied = applied;
        check.handled = handled;
        return check;
    }

    /** 글만 고쳤으면 관리자가 확인한 결과를 그대로 둔다. 날짜나 응답이 달라지면 관리자가 다시 본다 (#55). */
    public void change(ReviewInput input) {
        if (!checkedOn.equals(input.visitedOn()) || !answer.equals(input.answer()) || !Objects.equals(note, input.note())) {
            answer(input);
        }
    }

    private void answer(ReviewInput input) {
        checkedOn = input.visitedOn();
        answer = input.answer();
        note = input.note();
        applied = answer.equals(SAME);
        handled = false;
    }

    public Integer id() {
        return id;
    }

    public int placeId() {
        return placeId;
    }

    public int reviewId() {
        return reviewId;
    }

    public LocalDate checkedOn() {
        return checkedOn;
    }

    public String answer() {
        return answer;
    }

    public String note() {
        return note;
    }

    /** 마지막 확인일에 반영하는가. */
    public boolean applied() {
        return applied;
    }

    /** 관리자가 처리했는가. */
    public boolean handled() {
        return handled;
    }
}
