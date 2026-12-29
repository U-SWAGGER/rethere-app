package com.rethere.review.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ReviewJpaRepository extends JpaRepository<ReviewJpaEntity, Integer> {

    Optional<ReviewJpaEntity> findByIdAndDeletedAtIsNull(int id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ReviewJpaEntity> findByIdAndUserIdAndDeletedAtIsNull(int id, int userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReviewJpaEntity r WHERE r.id = :id")
    Optional<ReviewJpaEntity> findAnyForUpdate(int id);

    @Modifying
    @Query("UPDATE ReviewJpaEntity r SET r.deletedAt = :now WHERE r.id = :id AND r.userId = :userId AND r.deletedAt IS NULL")
    int hideMine(int id, int userId, Instant now);

    @Modifying
    @Query("UPDATE ReviewJpaEntity r SET r.deletedAt = :now WHERE r.id = :id")
    void hide(int id, Instant now);
}
