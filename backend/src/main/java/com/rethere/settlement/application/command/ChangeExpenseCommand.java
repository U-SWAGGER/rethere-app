package com.rethere.settlement.application.command;

import java.util.Map;

/** @param values 보낸 값만 들어 있다. 뺀 값은 그대로 두고 null은 비운다 */
public record ChangeExpenseCommand(int tripId, int id, Map<String, Object> values) {
}
