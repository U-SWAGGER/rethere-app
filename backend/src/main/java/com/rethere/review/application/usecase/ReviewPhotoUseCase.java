package com.rethere.review.application.usecase;

import java.util.UUID;

/** 리뷰 사진. 리뷰와 따로 올려서, 사진이 실패해도 글은 남는다. */
public interface ReviewPhotoUseCase {

    /** 사진 하나의 크기 */
    int MAX_BYTES = 5 * 1024 * 1024;

    /** 위치 정보를 지운 뒤에 저장한다. @return 새 사진의 번호 */
    int add(int reviewId, byte[] original);

    /** 지운 리뷰, 숨긴 장소, 위치를 공개하지 않는 장소의 사진은 없는 것과 같다. 사진으로 위치가 드러날 수 있다 (docs/11). */
    PhotoView get(int id);

    void remove(int id);

    /** @param file 저장한 이름. 사진이 바뀌면 이름도 바뀐다 */
    record PhotoView(UUID file, byte[] jpeg) {
    }
}
