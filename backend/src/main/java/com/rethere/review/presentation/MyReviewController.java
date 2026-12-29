package com.rethere.review.presentation;

import com.rethere.review.application.usecase.MyReviewView;
import com.rethere.review.application.usecase.ReviewQueryUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 내가 쓴 리뷰. 내 기록의 "다녀온 곳"에 쓴다. */
@RestController
class MyReviewController {

    private final ReviewQueryUseCase reviews;

    MyReviewController(ReviewQueryUseCase reviews) {
        this.reviews = reviews;
    }

    /** 화면이 달마다 묶고 작품으로 거른다. */
    @GetMapping("/api/me/reviews")
    List<MyReviewView> list() {
        return reviews.mine();
    }
}
