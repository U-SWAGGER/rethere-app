package com.rethere.review.application.command;

import java.util.Map;

/** @param values 받은 값 그대로다. 읽는 규칙은 도메인에 있다 */
public record WriteReviewCommand(Map<String, Object> values) {
}
