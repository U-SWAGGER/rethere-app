package com.rethere.review.infrastructure.persistence;

import com.rethere.review.domain.model.StatusCheck;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "status_checks")
class StatusCheckJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private int placeId;
    private LocalDate checkedOn;
    private String answer;
    private String note;
    /** 자동 대조와 관리자가 남긴 것도 이 표에 들어온다. 여기서는 리뷰에서 온 것만 넣는다. */
    private String source;
    /** 리뷰를 완전히 지우면 DB가 비운다. */
    private Integer reviewId;
    private boolean applied;
    private boolean handled;

    protected StatusCheckJpaEntity() {
    }

    StatusCheckJpaEntity(StatusCheck check) {
        placeId = check.placeId();
        checkedOn = check.checkedOn();
        answer = check.answer();
        note = check.note();
        source = "REVIEW";
        reviewId = check.reviewId();
        applied = check.applied();
        handled = check.handled();
    }

    StatusCheck toDomain() {
        return StatusCheck.restore(id, placeId, reviewId, checkedOn, answer, note, applied, handled);
    }
}
