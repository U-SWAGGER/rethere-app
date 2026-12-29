package com.rethere.review.application.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 화면에 보여줄 리뷰와 신고를 모아 읽는다. 다른 컨텍스트의 값은 번호만 준다. 지운 리뷰는 없다. */
public interface ReviewReader {

    Summary summary(int placeId);

    /** 현장 상태마다 고른 사람 수. 한 사람이 여러 번 골라도 한 명이다. */
    Map<String, Integer> answers(int placeId);

    /** 최근에 방문한 것부터다. */
    List<Row> ofPlace(int placeId, int limit, int offset);

    /** 최근에 방문한 것부터다. */
    List<Row> ofUser(int userId);

    /** 대기 중인 신고와 요청. 먼저 들어온 것부터다. */
    List<ReportRow> waitingReports();

    /** @param average 리뷰가 없으면 null이다 */
    record Summary(int total, BigDecimal average) {
    }

    /** @param answer 확인 기록이 없으면 note와 함께 null이다 */
    record Row(int id, int userId, int placeId, LocalDate visitedOn, int rating, String answer, String note, String content,
            boolean noWork, List<Integer> workIds, List<String> tags, boolean edited, List<Integer> photos) {
    }

    /** 고치기 요청이면 reviewId와 userId부터 content까지가 null이다. */
    record ReportRow(int id, Integer reviewId, String reason, String note, Instant createdAt, int placeId, Integer userId,
            LocalDate visitedOn, Integer rating, String content) {
    }
}
