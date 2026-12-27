package com.rethere.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ClosedWeekdaysTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "월요일|1", "매주 월요일|1", "매주 월요일 휴무|1", "월~목요일|1234", "금~월요일|1567", "월·화요일|12",
            "매주 월, 화요일|12", "토요일, 일요일|67", "월요일, 1월 1일, 설·추석 연휴|1", "월요일, 12~3월|1",
            "1월 1일, 매주 화요일|2", "월요일(공휴일이면 다음 날)|1", "월요일, 둘째 화요일|1", "월요일, 일정하지 않음|1"})
    void 매주_쉬는_요일을_찾는다(String text, String days) {
        assertThat(ClosedWeekdays.of(text).stream().map(DayOfWeek::getValue).map(String::valueOf)
                .collect(Collectors.joining())).isEqualTo(days);
    }

    @ParameterizedTest
    @ValueSource(strings = {"연중무휴", "일정하지 않음", "설날 당일", "설날·추석", "1월 1일", "둘째 월요일", "매월 둘째·넷째 월요일",
            "매월 첫째, 셋째 월요일", "격주 월요일", "매월 마지막 주 월요일", "공휴일", "토·일·공휴일", "월요일(동절기)", "12~3월", ""})
    void 매주가_아니면_찾지_않는다(String text) {
        assertThat(ClosedWeekdays.of(text)).isEmpty();
    }
}
