package com.rethere.review.application.usecase;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 보낸 사람은 관리자에게도 주지 않는다. 리뷰를 쓴 사람에게 알려질 길을 만들지 않는다.
 *
 * @param reviewId 신고한 리뷰. 고치기 요청이면 null이고, userId부터 content까지도 null이다
 * @param reason 값은 V 파일의 reports에 있다
 * @param note 고치기 요청에 적은 글. 없으면 null이다
 * @param open 장소 화면이 열리는가. 숨겼거나, 위치를 공개하지 않는데 안내가 없으면 거짓이다
 * @param nickname 리뷰를 쓴 사람. userId는 그 사람의 번호이고 계정을 정지할 때 쓴다
 */
public record ReportView(int id, Integer reviewId, String reason, String note, Instant createdAt, int placeId,
        String placeName, boolean open, Integer userId, String nickname, LocalDate visitedOn, Integer rating,
        String content) {
}
