package com.rethere.review.application.command;

import java.util.Map;

/** @param values 받은 값 그대로다. 신고인지 고치기 요청인지 본 뒤에 읽는다 */
public record ResolveReportCommand(int id, Map<String, Object> values) {
}
