package com.rethere.review.infrastructure.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "review_photos")
class ReviewPhotoJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private int reviewId;
    private UUID file;

    protected ReviewPhotoJpaEntity() {
    }

    ReviewPhotoJpaEntity(int reviewId, UUID file) {
        this.reviewId = reviewId;
        this.file = file;
    }

    Integer id() {
        return id;
    }
}
