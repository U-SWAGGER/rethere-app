package com.rethere.settlement.application.command;

import java.util.Map;

/** @param values 받은 값 그대로다. 권한을 본 뒤에 읽어야 해서 형식을 미리 보지 않는다 (docs/18) */
public record AddExpenseCommand(int tripId, Map<String, Object> values) {
}
