package com.rethere.review.infrastructure.persistence;

import com.rethere.review.domain.model.StatusCheck;
import com.rethere.review.domain.repository.StatusCheckRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
class StatusCheckRepositoryAdapter implements StatusCheckRepository {

    private final StatusCheckJpaRepository jpa;
    private final EntityManager entities;

    StatusCheckRepositoryAdapter(StatusCheckJpaRepository jpa, EntityManager entities) {
        this.jpa = jpa;
        this.entities = entities;
    }

    @Override
    public void add(StatusCheck check) {
        entities.detach(jpa.saveAndFlush(new StatusCheckJpaEntity(check)));
    }

    @Override
    public Optional<StatusCheck> findByReviewForUpdate(int reviewId) {
        return jpa.findByReviewId(reviewId).map(entity -> {
            entities.detach(entity);
            return entity.toDomain();
        });
    }

    @Override
    public void update(StatusCheck check) {
        jpa.change(check.id(), check.checkedOn(), check.answer(), check.note(), check.applied(), check.handled());
    }

    @Override
    public void removeByReview(int reviewId) {
        jpa.removeByReview(reviewId);
    }

    @Override
    public Optional<LocalDate> lastAppliedOn(int placeId) {
        return jpa.lastAppliedOn(placeId);
    }
}
