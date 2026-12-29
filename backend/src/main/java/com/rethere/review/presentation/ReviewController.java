package com.rethere.review.presentation;

import com.rethere.review.application.command.ChangeReviewCommand;
import com.rethere.review.application.command.WriteReviewCommand;
import com.rethere.review.application.usecase.ReviewCommandUseCase;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 방문 리뷰 쓰기, 고치기, 지우기 (docs/03).
 *
 * <p>요청을 Map 그대로 넘긴다. 형식을 정해 받으면 별점 4.5가 4로 바뀌고, 남의 리뷰에 404가 아니라 400을 주게 된다 (docs/20 7장).
 */
@RestController
class ReviewController {

    private final ReviewCommandUseCase reviews;

    ReviewController(ReviewCommandUseCase reviews) {
        this.reviews = reviews;
    }

    record Created(int id) {
    }

    /**
     * 꼭 보내는 것은 placeId, visitedOn("2027-01-14"), rating(1~5), status(SAME, CHANGED, GONE, WRONG_LOCATION, OTHER)와
     * 작품이다. 작품은 workIds나 noWork(true) 가운데 하나만 보낸다. status가 OTHER면 statusNote도 꼭 보낸다.
     * tags, content, tripId는 빼도 된다.
     *
     * <p>볼 수 없는 장소나 여행은 404, 위치를 공개하지 않는 장소는 409, 잘못된 값은 400이다.
     */
    @PostMapping("/api/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    Created create(@RequestBody Map<String, Object> body) {
        return new Created(reviews.write(new WriteReviewCommand(body)));
    }

    /**
     * 쓸 때와 같은 값을 모두 보낸다. 빼면 비운다. 장소와 여행은 바꾸지 않으므로 보내도 보지 않는다.
     * 확인 기록도 고친 값으로 바뀐다. 내 리뷰가 아니거나 지웠으면 404이고, 나머지 오류는 쓸 때와 같다.
     */
    @PatchMapping("/api/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@PathVariable int id, @RequestBody Map<String, Object> body) {
        reviews.change(new ChangeReviewCommand(id, body));
    }

    /** 내 리뷰가 아니거나 이미 지웠으면 404다. */
    @DeleteMapping("/api/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable int id) {
        reviews.remove(id);
    }
}
