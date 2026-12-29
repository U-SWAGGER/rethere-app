package com.rethere.review.infrastructure.persistence;

import com.rethere.review.domain.model.Review;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "reviews")
class ReviewJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private int userId;
    private int placeId;
    private Integer tripId;
    private LocalDate visitedOn;
    private int rating;
    private String content;
    private boolean noWork;
    private Instant updatedAt;
    private Instant deletedAt;

    @ElementCollection
    @CollectionTable(name = "review_works", joinColumns = @JoinColumn(name = "review_id"))
    @Column(name = "work_id")
    private Set<Integer> workIds = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "review_tags", joinColumns = @JoinColumn(name = "review_id"))
    @Column(name = "tag")
    private Set<String> tags = new HashSet<>();

    protected ReviewJpaEntity() {
    }

    ReviewJpaEntity(Review review) {
        userId = review.userId();
        placeId = review.placeId();
        tripId = review.tripId();
        apply(review);
    }

    /** 바뀔 수 있는 값만 옮긴다. 묶음은 달라진 줄만 넣고 뺀다. */
    final void apply(Review review) {
        visitedOn = review.visitedOn();
        rating = review.rating();
        content = review.content();
        noWork = review.noWork();
        updatedAt = review.updatedAt();
        workIds.retainAll(review.workIds());
        workIds.addAll(review.workIds());
        tags.retainAll(review.tags());
        tags.addAll(review.tags());
    }

    Integer id() {
        return id;
    }

    Review toDomain() {
        return Review.restore(id, userId, placeId, tripId, visitedOn, rating, content, noWork, workIds, tags, updatedAt,
                deletedAt);
    }
}
