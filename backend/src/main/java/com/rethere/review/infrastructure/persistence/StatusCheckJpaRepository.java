package com.rethere.review.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface StatusCheckJpaRepository extends JpaRepository<StatusCheckJpaEntity, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StatusCheckJpaEntity> findByReviewId(int reviewId);

    @Modifying
    @Query("UPDATE StatusCheckJpaEntity c SET c.checkedOn = :checkedOn, c.answer = :answer, c.note = :note,"
            + " c.applied = :applied, c.handled = :handled WHERE c.id = :id")
    void change(int id, LocalDate checkedOn, String answer, String note, boolean applied, boolean handled);

    @Modifying
    @Query("DELETE FROM StatusCheckJpaEntity c WHERE c.reviewId = :reviewId")
    void removeByReview(int reviewId);

    @Query("SELECT max(c.checkedOn) FROM StatusCheckJpaEntity c WHERE c.placeId = :placeId AND c.applied = true")
    Optional<LocalDate> lastAppliedOn(int placeId);
}
