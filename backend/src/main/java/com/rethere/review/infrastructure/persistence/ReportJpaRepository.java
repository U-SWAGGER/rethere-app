package com.rethere.review.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ReportJpaRepository extends JpaRepository<ReportJpaEntity, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ReportJpaEntity t WHERE t.id = :id")
    Optional<ReportJpaEntity> findForUpdate(int id);

    boolean existsByReviewIdAndUserId(int reviewId, int userId);

    @Query(nativeQuery = true, value = "SELECT count(*) FROM reports"
            + " WHERE user_id = :userId AND created_at > now() - interval '24 hours'")
    int countLastDay(int userId);

    @Modifying
    @Query("UPDATE ReportJpaEntity t SET t.status = :status WHERE t.id = :id")
    void close(int id, String status);

    @Modifying
    @Query("UPDATE ReportJpaEntity t SET t.status = 'ACCEPTED' WHERE t.reviewId = :reviewId AND t.status = 'WAITING'")
    void acceptAll(int reviewId);
}
