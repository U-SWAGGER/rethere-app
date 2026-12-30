package com.rethere.global.log;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.BatchUpdateException;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class SafeStackTracePrinterTest {

    private static final String SECRET = "지어낸-비밀-7f3a";
    private final SafeStackTracePrinter printer = new SafeStackTracePrinter();

    @Test
    void 원인과_함께_생긴_예외까지_글을_빼고_종류와_코드와_위치만_적는다() {
        var sql = new SQLException("Key (nickname)=(" + SECRET + ") already exists", "23505");
        sql.setNextException(new SQLException(SECRET));
        var top = new IllegalStateException(SECRET, new RuntimeException("감쌈 " + SECRET, sql));
        top.addSuppressed(new IllegalArgumentException(SECRET, new BatchUpdateException(SECRET, "22001", new int[0])));

        String printed = printer.printStackTraceToString(top);

        assertThat(printed).doesNotContain(SECRET).doesNotContain("nickname")
                .startsWith("java.lang.IllegalStateException\n")
                .contains("\tat com.rethere.global.log.SafeStackTracePrinterTest.")
                .contains("Suppressed: java.lang.IllegalArgumentException\n")
                .contains("Caused by: java.sql.BatchUpdateException [SQLSTATE 22001]\n")
                .contains("Caused by: java.sql.SQLException [SQLSTATE 23505]\n");
    }

    @Test
    void 코드_자리에_다른_글이_있으면_적지_않는다() {
        assertThat(printer.printStackTraceToString(new SQLException("x", SECRET))).doesNotContain(SECRET)
                .doesNotContain("SQLSTATE");
    }

    @Test
    void 원인이_돌고_돌아도_끝난다() {
        var a = new IllegalStateException(SECRET);
        var b = new IllegalArgumentException(SECRET, a);
        a.initCause(b);
        a.addSuppressed(b);
        assertThat(printer.printStackTraceToString(a)).doesNotContain(SECRET).hasSizeLessThan(20_000);
    }

    /** 글을 바꿔치기한 예외도 toString과 getMessage를 부르지 않으므로 새지 않는다. */
    @Test
    void 예외가_스스로_적는_글도_쓰지_않는다() {
        var tricky = new RuntimeException() {
            @Override
            public String getMessage() {
                throw new AssertionError("글을 읽었다");
            }

            @Override
            public String toString() {
                throw new AssertionError("글을 읽었다");
            }
        };
        assertThat(printer.printStackTraceToString(tricky)).contains("SafeStackTracePrinterTest$");
    }
}
