package com.rethere.review.domain.repository;

import java.util.Optional;
import java.util.UUID;

public interface ReviewPhotoRepository {

    int count(int reviewId);

    /** @return 새 번호 */
    int add(int reviewId, UUID file);

    /** 지운 리뷰의 사진은 없다. */
    Optional<Photo> find(int id);

    /** @return 지운 사진의 파일. 내 사진이 아니거나 리뷰를 지웠으면 비어 있다 */
    Optional<UUID> removeMine(int id, int userId);

    record Photo(int placeId, UUID file) {
    }
}
