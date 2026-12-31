package com.rethere.review.infrastructure.persistence;

import com.rethere.review.domain.model.Review;
import com.rethere.review.domain.repository.ReviewRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 엔티티를 JPA에 맡겨 두지 않는다. 읽거나 넣거나 고치면 바로 DB에 적고 떼어 낸다. 까닭은 정산의 ExpenseRepositoryAdapter와 같다.
 */
@Repository
class ReviewRepositoryAdapter implements ReviewRepository {

    private static final String OLD =
            "(SELECT id FROM reviews WHERE deleted_at <= now() - make_interval(days => :days))";

    private final ReviewJpaRepository jpa;
    private final EntityManager entities;
    private final JdbcClient jdbc;

    ReviewRepositoryAdapter(ReviewJpaRepository jpa, EntityManager entities, JdbcClient jdbc) {
        this.jpa = jpa;
        this.entities = entities;
        this.jdbc = jdbc;
    }

    @Override
    public int add(Review review) {
        var entity = jpa.saveAndFlush(new ReviewJpaEntity(review));
        entities.detach(entity);
        return entity.id();
    }

    @Override
    public void update(Review review) {
        var entity = jpa.findById(review.id()).orElseThrow();
        entity.apply(review);
        jpa.flush();
        entities.detach(entity);
    }

    @Override
    public Optional<Review> find(int id) {
        return jpa.findByIdAndDeletedAtIsNull(id).map(this::detach);
    }

    @Override
    public Optional<Review> findMineForUpdate(int id, int userId) {
        return jpa.findByIdAndUserIdAndDeletedAtIsNull(id, userId).map(this::detach);
    }

    @Override
    public Optional<Review> findAnyForUpdate(int id) {
        return jpa.findAnyForUpdate(id).map(this::detach);
    }

    @Override
    public boolean hideMine(int id, int userId, Instant now) {
        return jpa.hideMine(id, userId, now) > 0;
    }

    @Override
    public void hide(int id, Instant now) {
        jpa.hide(id, now);
    }

    /** 잠그는 순서와, 지우면서 파일 이름을 받는 것(RETURNING)이 있어서 SQL로 쓴다. */
    @Override
    public Purged purge(int days) {
        jdbc.sql("SELECT id FROM reviews WHERE id IN " + OLD + " ORDER BY id FOR UPDATE").param("days", days)
                .query(Integer.class).list();
        jdbc.sql("UPDATE status_checks SET note = NULL WHERE note IS NOT NULL AND review_id IN " + OLD)
                .param("days", days).update();
        List<UUID> files = jdbc.sql("DELETE FROM review_photos WHERE review_id IN " + OLD + " RETURNING file")
                .param("days", days).query(UUID.class).list();
        int reviews = jdbc.sql("DELETE FROM reviews WHERE deleted_at <= now() - make_interval(days => :days)")
                .param("days", days).update();
        return new Purged(reviews, files);
    }

    private Review detach(ReviewJpaEntity entity) {
        // 고른 작품과 문구는 떼어 내기 전에 읽어야 한다
        Review review = entity.toDomain();
        entities.detach(entity);
        return review;
    }
}
