package com.rethere.global.log;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.OutputStreamAppender;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.awaitility.Awaitility;
import org.slf4j.LoggerFactory;
import org.springframework.boot.logging.logback.StructuredLogEncoder;
import tools.jackson.databind.json.JsonMapper;

/**
 * 배포용 구성과 같은 JSON으로 로그를 받아 둔다. 화면에 나오는 글을 읽지 않는 까닭: Logback은 JVM에서 처음 켠 서버의 모양을
 * 계속 써서, 다른 시험이 먼저 돌면 이 시험의 서버에 JSON을 켜도 글로 나온다.
 */
final class LogLines {

    private static final JsonMapper JSON = new JsonMapper();

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final OutputStreamAppender<ILoggingEvent> appender = new OutputStreamAppender<>();
    private final Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);

    /** 서버가 켜진 뒤에 부른다. 칸의 이름과 예외를 적는 방법은 application.yaml에서 온다. */
    void start() {
        LoggerContext context = root.getLoggerContext();
        var encoder = new StructuredLogEncoder();
        encoder.setContext(context);
        encoder.setFormat("logstash");
        encoder.setCharset(StandardCharsets.UTF_8);
        encoder.start();
        appender.setContext(context);
        appender.setEncoder(encoder);
        appender.setOutputStream(bytes);
        appender.start();
        root.addAppender(appender);
    }

    void stop() {
        root.detachAppender(appender);
        appender.stop();
    }

    /** 지금까지 남은 것 모두. */
    String text() {
        return bytes.toString(StandardCharsets.UTF_8);
    }

    /** 한 줄에 JSON 하나가 아니면 실패한다. */
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> all() {
        return text().lines().map(line -> (Map<String, Object>) JSON.readValue(line, Map.class)).toList();
    }

    /** 요청 하나가 남긴 줄. 답을 받은 뒤에 적히기도 해서, 끝났다는 줄이 나올 때까지 기다린다. */
    List<Map<String, Object>> of(String requestId) {
        Awaitility.await().atMost(Duration.ofSeconds(5)).pollInterval(Duration.ofMillis(20))
                .until(() -> now(requestId).stream().anyMatch(line -> line.containsKey("route")));
        return now(requestId);
    }

    /** 요청이 끝났다는 줄. 하나만 있어야 한다. */
    Map<String, Object> end(String requestId) {
        var ends = of(requestId).stream().filter(line -> line.containsKey("route")).toList();
        assertThat(ends).hasSize(1);
        return ends.getFirst();
    }

    /** 요청 하나가 남긴 ERROR. 함께 켜져 있는 다른 시험의 서버가 남긴 것은 세지 않는다. */
    List<Map<String, Object>> errors(String requestId) {
        return of(requestId).stream().filter(line -> "ERROR".equals(line.get("level"))).toList();
    }

    private List<Map<String, Object>> now(String requestId) {
        return all().stream().filter(line -> requestId.equals(line.get("requestId"))).toList();
    }
}
