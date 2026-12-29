package com.rethere.review.domain.model;

import com.rethere.global.domain.InvalidValueException;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 받은 값을 읽는 규칙. 리뷰와 신고가 함께 쓴다. */
final class Values {

    private Values() {
    }

    static int number(Object value, String message) {
        if (value instanceof Integer number) {
            return number;
        }
        throw new InvalidValueException(message);
    }

    /** 없으면 빈 묶음이고, 같은 것을 두 번 보내면 하나로 본다. */
    static <T> Set<T> distinct(Object value, Class<T> type, String message) {
        Collection<?> items = value == null ? List.of() : value instanceof List<?> list ? list : null;
        if (items == null || !items.stream().allMatch(type::isInstance)) {
            throw new InvalidValueException(message);
        }
        return items.stream().map(type::cast).collect(Collectors.toSet());
    }

    /** 앞뒤 공백을 뺀 글. 보이는 글자가 없으면 null이다. 줄바꿈은 lines일 때만 받는다. */
    static String text(Object value, int max, boolean lines, String message) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof String input)) {
            throw new InvalidValueException(message);
        }
        String text = input.replace("\r\n", "\n").replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        // \p{Cs}는 짝이 없는 이모지 반쪽이다. DB에 넣을 수 없다
        if ((lines ? text.replace("\n", "") : text).matches("(?s).*[\\p{Cc}\\p{Cs}].*") || text.length() > max) {
            throw new InvalidValueException(message);
        }
        return text.matches("[\\s\\p{Z}\\p{Cf}]*") ? null : text;
    }
}
