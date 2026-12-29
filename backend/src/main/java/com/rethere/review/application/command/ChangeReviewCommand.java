package com.rethere.review.application.command;

import java.util.Map;

/** @param values 받은 값 그대로다. 내 리뷰인지 본 뒤에 읽어야 해서 형식을 미리 보지 않는다 */
public record ChangeReviewCommand(int id, Map<String, Object> values) {
}
