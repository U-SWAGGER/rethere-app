package com.rethere;

import static org.assertj.core.api.Assertions.assertThat;

import com.rethere.user.TestUsers;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.regex.Pattern;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * 메트릭이 docs/22의 4장대로 나오는지, 관리 포트로만 나오는지 본다. 배포용 구성(compose.deploy.yaml)과 같은 설정으로 켠다.
 * 비밀값은 지어낸 것이다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "management.endpoints.web.exposure.include=health,prometheus"})
@Testcontainers
class MetricsTest {

    private static final String PLANTED = "JIEONAEN-BIMIL-VALUE";

    @TestConfiguration
    static class App {

        /** 이 시험의 서버에만 있다. 처리하지 못한 예외를 만든다. */
        @RestController
        static class Boom {
            @GetMapping("/api/boom")
            String boom() {
                throw new IllegalStateException(PLANTED);
            }
        }

        /** X-Test-User에 적은 사용자로 로그인한 것으로 본다. */
        @Bean
        FilterRegistrationBean<jakarta.servlet.Filter> testLogin() {
            var filter = new FilterRegistrationBean<jakarta.servlet.Filter>((request, response, chain) -> {
                var http = (jakarta.servlet.http.HttpServletRequest) request;
                String user = http.getHeader("X-Test-User");
                if (user != null) {
                    http.getSession().setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                            new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(user, null, List.of())));
                }
                chain.doFilter(request, response);
            });
            filter.setOrder(Ordered.HIGHEST_PRECEDENCE);
            return filter;
        }
    }

    @Container
    @ServiceConnection
    static final CopiedDb DB = new CopiedDb();

    @LocalServerPort
    int port;

    @LocalManagementPort
    int management;

    @Autowired
    JdbcTemplate jdbc;

    final HttpClient client = HttpClient.newHttpClient();

    @Test
    void 메트릭은_관리_포트에서만_나온다() throws Exception {
        assertThat(get(management, "/actuator/prometheus").statusCode()).isEqualTo(200);
        assertThat(get(management, "/actuator/env").statusCode()).isIn(401, 404);
        assertThat(get(port, "/actuator/prometheus").statusCode()).isIn(401, 404);
        assertThat(get(port, "/healthz").body()).contains("\"status\":\"UP\"");
        assertThat(get(port, "/healthz").body()).doesNotContain("components");
    }

    @Test
    void 요청은_주소의_틀로만_세고_통이_있고_처리하지_못한_예외는_5xx다() throws Exception {
        get(port, "/api/shared/" + PLANTED + "?q=" + PLANTED);
        get(port, "/none/" + PLANTED);
        int member = TestUsers.member(jdbc);
        assertThat(client.send(request(port, "/api/boom").header("X-Test-User", String.valueOf(member)).build(),
                HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(500);

        Awaitility.await().untilAsserted(() -> assertThat(metrics())
                .containsPattern("http_server_requests_seconds_bucket\\{[^}]*uri=\"/api/shared/\\{key}\"[^}]*le=")
                .containsPattern("http_server_requests_seconds_count\\{[^}]*status=\"500\"[^}]*uri=\"/api/boom\""));
        assertThat(metrics()).doesNotContain(PLANTED).contains("jvm_memory_used_bytes", "jvm_memory_max_bytes",
                "hikaricp_connections_active", "hikaricp_connections_pending", "disk_free_bytes", "disk_total_bytes");
    }

    @Test
    void 로그인_실패는_회사마다_세고_취소는_세지_않는다() throws Exception {
        for (String company : List.of("kakao", "naver", "google", "other")) {
            assertThat(metrics()).contains("rethere_login_failures_total{company=\"" + company + "\"}");
        }
        double kakao = value("rethere_login_failures_total{company=\"kakao\"}");
        double naver = value("rethere_login_failures_total{company=\"naver\"}");
        get(port, "/api/login/callback/kakao?code=" + PLANTED + "&state=" + PLANTED);
        assertThat(value("rethere_login_failures_total{company=\"kakao\"}")).isEqualTo(kakao + 1);
        get(port, "/api/login/callback/" + PLANTED + "?code=c&state=s");
        assertThat(value("rethere_login_failures_total{company=\"naver\"}")).isEqualTo(naver);
        assertThat(metrics()).doesNotContain(PLANTED);
    }

    @Test
    void 사진_실패와_실시간_연결은_0부터_나온다() throws Exception {
        assertThat(metrics()).contains("rethere_photo_failures_total{operation=\"save\"}",
                "rethere_photo_failures_total{operation=\"read\"}", "rethere_photo_failures_total{operation=\"delete\"}");
        assertThat(value("rethere_trip_events_connections")).isZero();
    }

    private String metrics() throws Exception {
        return get(management, "/actuator/prometheus").body();
    }

    private double value(String series) throws Exception {
        var line = Pattern.compile("^" + Pattern.quote(series) + " (\\S+)$", Pattern.MULTILINE).matcher(metrics());
        assertThat(line.find()).as(series).isTrue();
        return Double.parseDouble(line.group(1));
    }

    private static HttpRequest.Builder request(int port, String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> get(int port, String path) throws Exception {
        return client.send(request(port, path).build(), HttpResponse.BodyHandlers.ofString());
    }
}
