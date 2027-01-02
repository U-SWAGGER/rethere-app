package com.rethere.global.log;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.ServletRequestEvent;
import jakarta.servlet.ServletRequestListener;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.error.DefaultErrorAttributes;
import org.springframework.boot.webmvc.error.ErrorAttributes;
import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 진짜 Tomcat에 요청해서 본다. DB는 켜지 않는다. 비밀값은 모두 지어낸 것이다.
 * 요청을 받는 스레드가 하나뿐이라, 앞 요청의 번호가 남아 있으면 바로 드러난다.
 */
@SpringBootTest(classes = RequestLogFilterTest.App.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.tomcat.threads.max=1", "server.tomcat.threads.min-spare=1",
            "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                    + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
                    + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration"})
class RequestLogFilterTest {

    private static final String PLANTED = "JIEONAEN-BIMIL-VALUE";

    // @SpringBootConfiguration으로 두면 이 폴더의 다른 시험이 앱 대신 이것을 켠다
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({RequestLogFilter.class, Api.class})
    static class App {

        @Bean
        SecurityFilterChain security(HttpSecurity http) {
            return http.authorizeHttpRequests(r -> r.requestMatchers("/private").authenticated().anyRequest().permitAll())
                    .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .build();
        }

        /** 필터보다 바깥에서 본다. 요청을 받기 전과 끝난 뒤에 스레드에 번호가 남아 있으면 안 된다. */
        @Bean
        ServletRequestListener outside() {
            return new ServletRequestListener() {
                @Override
                public void requestInitialized(ServletRequestEvent event) {
                    LEFT_OVER.add(String.valueOf(MDC.get(RequestId.KEY)));
                }

                @Override
                public void requestDestroyed(ServletRequestEvent event) {
                    LEFT_OVER.add(String.valueOf(MDC.get(RequestId.KEY)));
                }
            };
        }

        /** 오류 화면을 만드는 동안(ERROR dispatch)에도 같은 번호가 붙는지 본다. */
        @Bean
        ErrorAttributes errorAttributes() {
            return new DefaultErrorAttributes() {
                @Override
                public Map<String, Object> getErrorAttributes(WebRequest request, ErrorAttributeOptions options) {
                    LoggerFactory.getLogger("시험").info("오류 화면");
                    return super.getErrorAttributes(request, options);
                }
            };
        }
    }

    @RestController
    static class Api {

        @GetMapping("/t/ok/{key}")
        String ok(@PathVariable String key) {
            LoggerFactory.getLogger("시험").info("처리하는 중");
            return "ok";
        }

        @PostMapping("/t/ok/{key}")
        String post(@PathVariable String key) {
            return "ok";
        }

        @GetMapping("/t/boom")
        String boom() {
            var e = new IllegalStateException(PLANTED, new SQLException("Detail: (" + PLANTED + ")", "23505"));
            e.addSuppressed(new IllegalArgumentException(PLANTED));
            throw e;
        }

        @GetMapping("/t/error")
        String error() {
            throw new AssertionError(PLANTED);
        }

        @GetMapping("/t/gateway")
        String gateway() {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, PLANTED);
        }

        @GetMapping("/t/half")
        void half(HttpServletResponse response) throws IOException {
            response.getOutputStream().print("절반".getBytes(StandardCharsets.UTF_8).length);
            response.flushBuffer();
            throw new IllegalStateException(PLANTED);
        }

        @GetMapping("/t/async")
        Callable<String> async() {
            return () -> "ok";
        }

        @GetMapping("/t/async-boom")
        Callable<String> asyncBoom() {
            return () -> {
                throw new IllegalStateException(PLANTED);
            };
        }

        @GetMapping(path = "/t/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter stream() throws IOException {
            var emitter = new SseEmitter(0L);
            emitter.send("열림");
            STREAM.set(emitter);
            return emitter;
        }
    }

    static final List<String> LEFT_OVER = new CopyOnWriteArrayList<>();
    static final AtomicReference<SseEmitter> STREAM = new AtomicReference<>();

    @LocalServerPort
    int port;

    final LogLines logs = new LogLines();

    final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void 받아_두기() {
        logs.start();
    }

    /** 어떤 시험이든 비밀값이 한 번이라도 나오거나, 스레드에 번호가 남으면 실패한다. */
    @AfterEach
    void 새지_않았고_스레드가_깨끗하다() {
        client.shutdownNow();
        logs.stop();
        assertThat(logs.text()).doesNotContain(PLANTED);
        assertThat(LEFT_OVER).containsOnly("null");
        LEFT_OVER.clear();
    }

    @Test
    void 칸을_채우고_주소는_틀만_남긴다() throws Exception {
        var response = get("/t/ok/" + PLANTED + "?q=" + PLANTED, "Referer", "http://localhost/shared/" + PLANTED);
        var lines = logs.of(id(response));
        assertThat(lines).hasSize(2).allSatisfy(line -> assertThat(line).containsKeys("time", "level", "logger", "message")
                .containsEntry("app", "rethere").doesNotContainKeys("@version", "level_value", "@timestamp"));
        assertThat(lines.getFirst()).containsEntry("message", "처리하는 중");
        assertThat(logs.end(id(response))).containsEntry("route", "/t/ok/{key}").containsEntry("method", "GET")
                .containsEntry("status", 200).containsEntry("result", "ok").containsEntry("feature", "global")
                .containsEntry("level", "INFO").containsKey("durationMs");
    }

    @Test
    void 밖에서_보낸_번호는_쓰지_않고_요청마다_다르다() throws Exception {
        String theirs = "123e4567-e89b-42d3-a456-426614174000";
        var first = get("/t/ok/a", "X-Request-Id", theirs);
        var second = get("/t/ok/a", "X-Request-Id", PLANTED);
        assertThat(id(first)).isNotEqualTo(theirs).isNotEqualTo(id(second)).matches("[0-9a-f-]{36}");
        assertThat(first.headers().allValues("X-Request-Id")).hasSize(1);
        logs.end(id(second));
        assertThat(logs.text()).doesNotContain(theirs);
    }

    @Test
    void Security가_막은_401과_403에도_번호가_있다() throws Exception {
        var unauthorized = get("/private");
        assertThat(unauthorized.statusCode()).isEqualTo(401);
        assertThat(logs.end(id(unauthorized))).containsEntry("status", 401).containsEntry("result", "rejected")
                .containsEntry("route", "unmatched");
        var forbidden = client.send(request("/t/ok/" + PLANTED).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(forbidden.statusCode()).isEqualTo(403);
        assertThat(logs.end(id(forbidden))).containsEntry("status", 403).containsEntry("result", "rejected");
        // 403은 오류 화면을 거친다. 거기서 남긴 줄에도 같은 번호가 붙는다
        assertThat(logs.of(id(forbidden))).anySatisfy(line -> assertThat(line).containsEntry("message", "오류 화면"));
    }

    @Test
    void 처리하지_못한_예외는_종류와_코드만_한_번_남고_답은_그대로다() throws Exception {
        var response = get("/t/boom");
        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).contains("\"status\":500", "\"error\":\"Internal Server Error\"", "\"path\":\"/t/boom\"");
        assertThat(logs.end(id(response))).containsEntry("status", 500).containsEntry("result", "error");
        var errors = logs.errors(id(response));
        assertThat(errors).hasSize(1);
        assertThat(errors.getFirst()).containsEntry("requestId", id(response)).containsEntry("message", "처리하지 못한 예외")
                .containsEntry("errorType", "java.sql.SQLException").containsEntry("errorCode", "23505");
        assertThat(errors.getFirst().get("stack").toString()).contains("Api.boom", "Suppressed: java.lang.IllegalArgumentException",
                "Caused by: java.sql.SQLException [SQLSTATE 23505]");
        assertThat(logs.of(id(response))).anySatisfy(line -> assertThat(line).containsEntry("message", "오류 화면"));
    }

    @Test
    void Error와_502도_글을_남기지_않는다() throws Exception {
        var error = get("/t/error");
        assertThat(error.statusCode()).isEqualTo(500);
        assertThat(logs.end(id(error))).containsEntry("result", "error");
        assertThat(logs.errors(id(error))).singleElement().satisfies(line -> assertThat(line)
                .containsEntry("errorType", "java.lang.AssertionError"));
        var gateway = get("/t/gateway");
        assertThat(logs.end(id(gateway))).containsEntry("status", 502).containsEntry("result", "error");
    }

    @Test
    void 답을_보내던_중이면_연결을_끊는다() throws Exception {
        String answer = raw("GET /t/half HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n");
        // 끝을 알리는 "0" 조각이 없어야 받는 쪽이 덜 받은 것을 안다
        assertThat(answer).startsWith("HTTP/1.1 200").doesNotEndWith("0\r\n\r\n");
        String id = answer.lines().filter(line -> line.startsWith("X-Request-Id: ")).findFirst().orElseThrow().substring(14);
        assertThat(logs.end(id)).containsEntry("result", "error");
        assertThat(logs.errors(id)).singleElement().satisfies(line -> assertThat(line)
                .containsEntry("errorType", "java.lang.IllegalStateException"));
    }

    @Test
    void 비동기_요청은_끝날_때_한_번_남는다() throws Exception {
        var ok = get("/t/async");
        assertThat(ok.body()).isEqualTo("ok");
        assertThat(logs.end(id(ok))).containsEntry("route", "/t/async").containsEntry("result", "ok");
        var boom = get("/t/async-boom");
        assertThat(boom.statusCode()).isEqualTo(500);
        assertThat(logs.end(id(boom))).containsEntry("status", 500).containsEntry("result", "error");
        assertThat(logs.errors(id(boom))).hasSize(1);
    }

    @Test
    void 실시간_연결은_열려_있는_동안_남기지_않고_끝날_때_남는다() throws Exception {
        var stream = client.send(request("/t/stream").build(), HttpResponse.BodyHandlers.ofInputStream());
        // 스레드가 하나뿐이다. 연결이 열려 있어도 다른 요청을 처리하고 번호가 섞이지 않는다
        var other = get("/t/ok/a");
        logs.end(id(other));
        assertThat(logs.all()).noneMatch(line -> id(stream).equals(line.get("requestId")));
        STREAM.get().complete();
        assertThat(logs.end(id(stream))).containsEntry("route", "/t/stream").containsEntry("result", "stream")
                .containsEntry("status", 200);
    }

    @Test
    void 화면을_닫아서_끊긴_실시간_연결은_오류가_아니다() throws Exception {
        HttpResponse<InputStream> stream = client.send(request("/t/stream").build(), HttpResponse.BodyHandlers.ofInputStream());
        String id = id(stream);
        stream.body().close();
        client.shutdownNow();
        org.awaitility.Awaitility.await().until(() -> {
            try {
                STREAM.get().send("a".repeat(10_000));
                return false;
            } catch (IOException | IllegalStateException e) {
                return true;
            }
        });
        assertThat(logs.end(id)).containsEntry("result", "stream");
        assertThat(logs.errors(id)).isEmpty();
    }

    @Test
    void 없는_주소와_이상한_요청은_원문을_남기지_않는다() throws Exception {
        assertThat(logs.end(id(get("/none/" + PLANTED)))).containsEntry("status", 404);
        assertThat(logs.end(id(get("/t/%6Fk/" + PLANTED)))).containsEntry("route", "/t/ok/{key}");
        // 주소에 %2F가 있으면 Tomcat이 우리 코드보다 먼저 막는다
        assertThat(get("/t/ok/" + PLANTED + "%2F..").statusCode()).isEqualTo(400);
        var method = client.send(request("/t/ok/a").method(PLANTED, HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(logs.end(id(method))).containsEntry("method", "OTHER");
        // Tomcat이 받은 글을 그대로 인용하는 것들이다
        raw("GET /t/ok/" + PLANTED + "<> HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n");
        raw("GET /t/ok/a HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nCookie: a=" + PLANTED + "\" \u0001\r\n\r\n");
        raw("GET /t/ok/a HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nCookie: " + PLANTED + "=a,\"b c\r\n\r\n");
        raw("GET /t/ok/a?q=%zz" + PLANTED + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n");
    }

    @Test
    void 상태_확인은_남기지_않는다() throws Exception {
        assertThat(get("/actuator/health").statusCode()).isEqualTo(200);
        assertThat(get("/healthz").statusCode()).isEqualTo(200);
        logs.end(id(get("/t/ok/a")));
        assertThat(logs.text()).doesNotContain("/actuator/health", "/healthz");
    }

    private static String id(HttpResponse<?> response) {
        return response.headers().firstValue(RequestLogFilter.HEADER).orElseThrow();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> get(String path, String... headers) throws Exception {
        var request = request(path);
        if (headers.length > 0) {
            request.headers(headers);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** HttpClient가 보내 주지 않는 잘못된 요청을 그대로 보낸다. */
    private String raw(String request) throws IOException {
        try (var socket = new Socket("localhost", port)) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(request.getBytes(StandardCharsets.ISO_8859_1));
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
