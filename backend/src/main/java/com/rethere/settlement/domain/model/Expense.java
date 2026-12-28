package com.rethere.settlement.domain.model;

import com.rethere.global.domain.InvalidValueException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 지출 하나. 적는 값의 규칙은 모두 여기에 있다 (docs/18).
 *
 * <p>값을 Map으로 받는다. 형식을 정해 받으면 1.5가 1로, "100"이 100으로 바뀌어 저장되고, 고칠 때 뺀 값과 null을 구분할 수 없다.
 */
public class Expense {

    static final int NAME_MAX = 30;
    static final int MEMO_MAX = 60;
    /** 화면의 금액 칸이 받는 아홉 자리까지다. */
    static final int AMOUNT_MAX = 999_999_999;

    private static final Set<String> FIELDS = Set.of("name", "amount", "payerId", "spentOn", "memo");

    private final Integer id;
    private final int tripId;
    private String name;
    private int amount;
    private Integer payerId;
    private LocalDate spentOn;
    private String memo;

    private Expense(Integer id, int tripId) {
        this.id = id;
        this.tripId = tripId;
    }

    /** 새로 적는다. 번호는 저장할 때 생긴다. */
    public static Expense write(int tripId, Map<String, Object> values) {
        var expense = new Expense(null, tripId);
        expense.read(values);
        return expense;
    }

    /** 저장된 것을 되살린다. */
    public static Expense restore(int id, int tripId, String name, int amount, Integer payerId, LocalDate spentOn,
            String memo) {
        var expense = new Expense(id, tripId);
        expense.name = name;
        expense.amount = amount;
        expense.payerId = payerId;
        expense.spentOn = spentOn;
        expense.memo = memo;
        return expense;
    }

    /** 고칠 값이 하나라도 있어야 한다. 지출을 찾기 전에 본다. */
    public static void requireChange(Map<String, Object> values) {
        if (Collections.disjoint(values.keySet(), FIELDS)) {
            throw new InvalidValueException("고칠 값이 없다");
        }
    }

    /** 보낸 값만 고친다. 낸 사람, 날짜, 메모는 null을 보내면 비운다. */
    public void change(Map<String, Object> values) {
        var merged = new HashMap<String, Object>();
        merged.put("name", name);
        merged.put("amount", amount);
        merged.put("payerId", payerId);
        merged.put("spentOn", spentOn == null ? null : spentOn.toString());
        merged.put("memo", memo);
        merged.putAll(values);
        read(merged);
    }

    private void read(Map<String, Object> values) {
        name = text(values.get("name"), NAME_MAX, "지출 항목은 1자부터 30자까지다");
        if (name == null) {
            throw new InvalidValueException("지출 항목은 1자부터 30자까지다");
        }
        if (!(values.get("amount") instanceof Integer won) || won < 1 || won > AMOUNT_MAX) {
            throw new InvalidValueException("금액은 1원부터 999,999,999원까지의 정수다");
        }
        amount = won;
        Object payer = values.get("payerId");
        if (payer != null && !(payer instanceof Integer)) {
            throw new InvalidValueException("낸 사람은 일행 번호다");
        }
        payerId = (Integer) payer;
        spentOn = date(values.get("spentOn"));
        memo = text(values.get("memo"), MEMO_MAX, "메모는 60자까지다");
    }

    /** 앞뒤 공백을 뺀 글. 보이는 글자가 없으면 null이고, 글자가 아니거나 제어 문자가 있거나 너무 길면 틀린 값이다. */
    private static String text(Object value, int max, String message) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof String input)) {
            throw new InvalidValueException(message);
        }
        String text = input.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        // \p{Cs}는 짝이 없는 이모지 반쪽이다. DB에 넣을 수 없다
        if (text.matches("(?s).*[\\p{Cc}\\p{Cs}].*") || text.length() > max) {
            throw new InvalidValueException(message);
        }
        return text.matches("[\\s\\p{Z}\\p{Cf}]*") ? null : text;
    }

    private static LocalDate date(Object value) {
        if (value == null) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse((String) value);
            // 해를 잘못 적은 것을 막는다. 여행 날짜와는 비교하지 않는다. 표를 미리 사기도 한다
            if (date.getYear() >= 1900 && date.getYear() <= 2100) {
                return date;
            }
        } catch (ClassCastException | DateTimeParseException e) {
            // 아래에서 틀린 값으로 알린다
        }
        throw new InvalidValueException("날짜는 2027-01-14 모양이다");
    }

    public Integer id() {
        return id;
    }

    public int tripId() {
        return tripId;
    }

    public String name() {
        return name;
    }

    public int amount() {
        return amount;
    }

    /** 낸 사람의 일행 번호(trip_members). 적지 않았으면 null이다. */
    public Integer payerId() {
        return payerId;
    }

    public LocalDate spentOn() {
        return spentOn;
    }

    public String memo() {
        return memo;
    }
}
