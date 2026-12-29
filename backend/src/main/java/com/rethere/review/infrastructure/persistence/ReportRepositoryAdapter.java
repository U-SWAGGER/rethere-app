package com.rethere.review.infrastructure.persistence;

import com.rethere.review.domain.model.Report;
import com.rethere.review.domain.repository.ReportRepository;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
class ReportRepositoryAdapter implements ReportRepository {

    private final ReportJpaRepository jpa;
    private final EntityManager entities;

    ReportRepositoryAdapter(ReportJpaRepository jpa, EntityManager entities) {
        this.jpa = jpa;
        this.entities = entities;
    }

    @Override
    public void add(Report report, int userId) {
        entities.detach(jpa.saveAndFlush(new ReportJpaEntity(report, userId)));
    }

    @Override
    public Optional<Report> find(int id) {
        return jpa.findById(id).map(this::detach);
    }

    @Override
    public Optional<Report> findForUpdate(int id) {
        return jpa.findForUpdate(id).map(this::detach);
    }

    @Override
    public boolean exists(int reviewId, int userId) {
        return jpa.existsByReviewIdAndUserId(reviewId, userId);
    }

    @Override
    public int countLastDay(int userId) {
        return jpa.countLastDay(userId);
    }

    @Override
    public void close(int id, boolean accepted) {
        jpa.close(id, accepted ? "ACCEPTED" : "REJECTED");
    }

    @Override
    public void acceptAll(int reviewId) {
        jpa.acceptAll(reviewId);
    }

    /** 떼어 두지 않으면 잠근 뒤에 다시 읽어도 잠그기 전의 상태가 나온다. */
    private Report detach(ReportJpaEntity entity) {
        entities.detach(entity);
        return entity.toDomain();
    }
}
