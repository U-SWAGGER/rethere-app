package com.rethere.global.log;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.springframework.boot.logging.StackTracePrinter;

/**
 * 예외의 종류와 위치만 적는다. <b>예외의 글은 적지 않는다.</b> 저장하려던 값, 주소, 외부 서비스의 답이 들어 있을 수 있고,
 * 어떤 라이브러리가 무엇을 넣는지 모두 알 수 없다. 원인(cause)과 함께 생긴 예외(suppressed)도 같다.
 * JSON 로그에 쓴다. application.yaml에서 이 클래스의 이름으로 고른다.
 */
public class SafeStackTracePrinter implements StackTracePrinter {

    // 앞쪽은 어디서 생겼는지, 그 뒤는 우리 코드가 어떻게 불렀는지만 본다. 나머지는 Spring과 Tomcat이 이어 부른 것이다
    private static final int FIRST_FRAMES = 15;
    private static final String OURS = "com.rethere.";
    private static final int MAX_THROWABLES = 20;

    @Override
    public void printStackTrace(Throwable throwable, Appendable out) throws IOException {
        print(throwable, "", out, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private void print(Throwable throwable, String label, Appendable out, Set<Throwable> seen) throws IOException {
        // 원인이 돌고 돌아 자기 자신일 수 있다
        if (throwable == null || seen.size() >= MAX_THROWABLES || !seen.add(throwable)) {
            return;
        }
        out.append(label).append(throwable.getClass().getName());
        String code = sqlState(throwable);
        if (code != null) {
            out.append(" [SQLSTATE ").append(code).append(']');
        }
        out.append('\n');
        StackTraceElement[] frames = throwable.getStackTrace();
        int skipped = 0;
        for (int i = 0; i < frames.length; i++) {
            if (i < FIRST_FRAMES || frames[i].getClassName().startsWith(OURS)) {
                out.append("\tat ").append(frames[i].toString()).append('\n');
            } else {
                skipped++;
            }
        }
        if (skipped > 0) {
            out.append("\t... ").append(String.valueOf(skipped)).append(" more\n");
        }
        for (Throwable suppressed : throwable.getSuppressed()) {
            print(suppressed, "Suppressed: ", out, seen);
        }
        print(throwable.getCause(), "Caused by: ", out, seen);
    }

    /** DB가 준 다섯 글자 오류 코드. 표나 값은 들어 있지 않다. 모양이 다르면 적지 않는다. */
    static String sqlState(Throwable throwable) {
        return throwable instanceof SQLException sql && sql.getSQLState() != null
                && sql.getSQLState().matches("[0-9A-Z]{5}") ? sql.getSQLState() : null;
    }
}
