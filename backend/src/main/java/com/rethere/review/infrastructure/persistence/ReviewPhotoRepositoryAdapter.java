package com.rethere.review.infrastructure.persistence;

import com.rethere.review.domain.repository.ReviewPhotoRepository;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ReviewPhotoRepositoryAdapter implements ReviewPhotoRepository {

    private final ReviewPhotoJpaRepository jpa;
    private final EntityManager entities;
    private final JdbcClient jdbc;

    ReviewPhotoRepositoryAdapter(ReviewPhotoJpaRepository jpa, EntityManager entities, JdbcClient jdbc) {
        this.jpa = jpa;
        this.entities = entities;
        this.jdbc = jdbc;
    }

    @Override
    public int count(int reviewId) {
        return jpa.countByReviewId(reviewId);
    }

    @Override
    public int add(int reviewId, UUID file) {
        var entity = jpa.saveAndFlush(new ReviewPhotoJpaEntity(reviewId, file));
        entities.detach(entity);
        return entity.id();
    }

    @Override
    public Optional<Photo> find(int id) {
        return jpa.findShown(id);
    }

    /** 두 번 함께 눌러도 한 번만 파일 이름을 받게, 지우면서 받는다(RETURNING). */
    @Override
    public Optional<UUID> removeMine(int id, int userId) {
        return jdbc.sql("""
                DELETE FROM review_photos p USING reviews r
                WHERE p.id = ? AND r.id = p.review_id AND r.user_id = ? AND r.deleted_at IS NULL RETURNING p.file
                """).params(id, userId).query(UUID.class).optional();
    }
}
