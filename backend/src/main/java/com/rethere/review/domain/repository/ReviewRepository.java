package com.rethere.review.domain.repository;

import com.rethere.review.domain.model.Review;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewRepository {

    /** @return 새 번호 */
    int add(Review review);

    /** 잠근 뒤에 부른다. */
    void update(Review review);

    /** 지우지 않은 것만 준다. */
    Optional<Review> find(int id);

    /** 내가 쓴, 지우지 않은 리뷰를 저장이 끝날 때까지 잠근다. */
    Optional<Review> findMineForUpdate(int id, int userId);

    /** 지운 것도 준다. 저장이 끝날 때까지 잠근다. */
    Optional<Review> findAnyForUpdate(int id);

    /** 바로 안 보이게 한다. @return 지웠는지. 내 리뷰가 아니거나 이미 지웠으면 거짓이다 */
    boolean hideMine(int id, int userId, Instant now);

    void hide(int id, Instant now);

    /**
     * 지운 지 days일이 지난 리뷰를 없앤다. 확인 기록은 날짜와 응답만 남긴다. 탈퇴할 때와 같다.
     * 탈퇴와 같이 리뷰를 번호 순서로 먼저 잠근다. 순서가 다르면 서로 기다리다 한쪽이 취소된다.
     */
    Purged purge(int days);

    /** @param files 함께 지워야 할 사진 파일 */
    record Purged(int reviews, List<UUID> files) {
    }
}
