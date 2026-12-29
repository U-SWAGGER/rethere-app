package com.rethere.review.infrastructure.persistence;

import com.rethere.review.domain.model.Report;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 보낸 때(created_at)는 DB가 적는다. 하루에 보낸 수를 DB의 시각으로 세기 때문이다. */
@Entity
@Table(name = "reports")
class ReportJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** 탈퇴하면 DB가 비운다. */
    private Integer userId;
    private Integer reviewId;
    private Integer placeId;
    private String reason;
    private String note;
    private String status;

    protected ReportJpaEntity() {
    }

    ReportJpaEntity(Report report, int userId) {
        this.userId = userId;
        reviewId = report.reviewId();
        placeId = report.placeId();
        reason = report.reason();
        note = report.note();
        status = report.status();
    }

    Report toDomain() {
        return new Report(reviewId, placeId, reason, note, status);
    }
}
