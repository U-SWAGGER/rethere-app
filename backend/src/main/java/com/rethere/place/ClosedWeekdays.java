package com.rethere.place;

import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 휴무일 글에서 매주 쉬는 요일만 찾는다. "월요일, 1월 1일"이면 월요일이다.
 * "설날 당일", "1월 1일", "둘째 월요일"처럼 날짜와 비교할 수 없는 것은 찾지 않는다. 못 찾았다고 쉬지 않는 것은 아니다.
 */
final class ClosedWeekdays {

    private static final String DAYS = "월화수목금토일";
    // 글의 처음이나 쉼표 뒤, "매주" 뒤에서 시작하는 "월요일", "월·화요일", "월~목요일"만 본다. 그래서 "둘째 월요일"과 "격주 월요일"은 빠진다.
    // 괄호로 조건이 붙으면 공휴일 이야기일 때만 매주로 본다. "월요일(동절기)"은 매주가 아니다
    private static final Pattern WEEKLY = Pattern.compile(
            "(?<=^\\s{0,3}|[,;/]\\s{0,3}|매주\\s{0,3})((?:[월화수목금토일](?:요일)?\\s*[~∼～·ㆍ,/-]\\s*)*[월화수목금토일]요일)"
                    + "(?=\\s*(?:$|[,;/]|\\([^)]*공휴일|정기|휴무|휴관|휴원))");
    private static final Pattern PART = Pattern.compile("([월화수목금토일])(?:요일)?\\s*([~∼～-]?)");

    private ClosedWeekdays() {
    }

    static Set<DayOfWeek> of(String text) {
        Set<DayOfWeek> found = EnumSet.noneOf(DayOfWeek.class);
        Matcher weekly = WEEKLY.matcher(text);
        while (weekly.find()) {
            Matcher part = PART.matcher(weekly.group(1));
            DayOfWeek from = null;
            while (part.find()) {
                DayOfWeek day = DayOfWeek.of(DAYS.indexOf(part.group(1)) + 1);
                // "금~월"처럼 주가 바뀌어도 이어진다
                for (DayOfWeek d = from == null ? day : from; d != day; d = d.plus(1)) {
                    found.add(d);
                }
                found.add(day);
                from = part.group(2).isEmpty() ? null : day;
            }
        }
        return found;
    }
}
