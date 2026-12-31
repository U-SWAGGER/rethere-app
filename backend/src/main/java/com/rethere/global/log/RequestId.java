package com.rethere.global.log;

import org.slf4j.MDC;

/** 지금 처리하는 요청의 번호. 로그의 모든 줄에 붙어서 요청 하나를 따라갈 수 있다 (docs/22). */
public final class RequestId {

    static final String KEY = "requestId";

    private RequestId() {
    }

    /** 닫으면 앞의 번호로 되돌린다. 스레드는 다시 쓰이므로 꼭 닫는다. */
    interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    static Scope open(String id) {
        String before = MDC.get(KEY);
        put(id);
        return () -> put(before);
    }

    /** 다른 스레드에 맡길 일에 지금 요청의 번호를 함께 넘긴다. 요청이 아닌 곳에서 부르면 번호 없이 돈다. */
    public static Runnable carry(Runnable task) {
        String id = MDC.get(KEY);
        return () -> {
            try (Scope scope = open(id)) {
                task.run();
            }
        };
    }

    private static void put(String id) {
        if (id == null) {
            MDC.remove(KEY);
        } else {
            MDC.put(KEY, id);
        }
    }
}
