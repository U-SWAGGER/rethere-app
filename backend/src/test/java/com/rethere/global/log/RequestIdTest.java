package com.rethere.global.log;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class RequestIdTest {

    @AfterEach
    void 비우기() {
        MDC.clear();
    }

    @Test
    void 닫으면_앞의_번호로_되돌린다() {
        try (var outer = RequestId.open("a")) {
            try (var inner = RequestId.open("b")) {
                assertThat(MDC.get(RequestId.KEY)).isEqualTo("b");
            }
            assertThat(MDC.get(RequestId.KEY)).isEqualTo("a");
        }
        assertThat(MDC.get(RequestId.KEY)).isNull();
    }

    @Test
    void 다른_스레드에_번호를_넘기고_실패해도_남기지_않는다() throws Exception {
        try (var one = Executors.newSingleThreadExecutor()) {
            Runnable seen;
            var ids = new java.util.ArrayList<String>();
            try (var scope = RequestId.open("a")) {
                seen = RequestId.carry(() -> {
                    ids.add(MDC.get(RequestId.KEY));
                    throw new IllegalStateException();
                });
            }
            assertThat(one.submit(seen)).failsWithin(java.time.Duration.ofSeconds(5));
            one.submit(() -> ids.add(MDC.get(RequestId.KEY))).get();
            // 요청이 아닌 곳에서 맡긴 일에는 번호가 없다
            one.submit(RequestId.carry(() -> ids.add(MDC.get(RequestId.KEY)))).get();
            assertThat(ids).containsExactly("a", null, null);
        }
    }
}
