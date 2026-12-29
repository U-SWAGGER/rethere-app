package com.rethere.review.infrastructure.persistence;

import com.rethere.review.domain.repository.ReviewPhotoRepository.Photo;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ReviewPhotoJpaRepository extends JpaRepository<ReviewPhotoJpaEntity, Integer> {

    int countByReviewId(int reviewId);

    @Query("SELECT new com.rethere.review.domain.repository.ReviewPhotoRepository$Photo(r.placeId, p.file)"
            + " FROM ReviewPhotoJpaEntity p JOIN ReviewJpaEntity r ON r.id = p.reviewId"
            + " WHERE p.id = :id AND r.deletedAt IS NULL")
    Optional<Photo> findShown(int id);
}
