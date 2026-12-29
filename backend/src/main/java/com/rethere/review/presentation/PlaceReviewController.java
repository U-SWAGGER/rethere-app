package com.rethere.review.presentation;

import com.rethere.review.application.usecase.PlaceReviewsView;
import com.rethere.review.application.usecase.ReviewQueryUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 장소의 리뷰. 로그인하지 않아도 본다. */
@RestController
class PlaceReviewController {

    private final ReviewQueryUseCase reviews;

    PlaceReviewController(ReviewQueryUseCase reviews) {
        this.reviews = reviews;
    }

    /** 없는 쪽은 400, 볼 수 없는 장소는 404다. */
    @GetMapping("/api/places/{id}/reviews")
    PlaceReviewsView list(@PathVariable int id, @RequestParam(defaultValue = "1") int page) {
        return reviews.ofPlace(id, page);
    }
}
