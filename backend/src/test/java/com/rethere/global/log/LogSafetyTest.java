package com.rethere.global.log;

import static org.assertj.core.api.Assertions.assertThat;

import com.rethere.CopiedDb;
import com.rethere.user.TestUsers;
import jakarta.persistence.EntityManager;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * 진짜 서버와 DB에 지어낸 비밀값을 보내고, 로그 어디에도 없는지 본다 (docs/22 "남기지 않는 것").
 * 값마다 다른 글자를 써서, 새면 무엇이 샜는지 안다. 진짜 키와 개인정보는 쓰지 않는다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, 
        properties = "rethere.kakao-admin-key=JIEONAEN-ADMIN-KEY")
@Testcontainers
class LogSafetyTest {

    private static final String LINK = "JieonaenYeolsoeForLinkOnly";
    private static final String SEARCH = "지어낸검색어";
    private static final String TITLE = "지어낸여행제목";
    private static final String NICKNAME = "지어낸별명";
    private static final String CODE = "JieonaenLoginCode";
    private static final String STATE = "JieonaenState";
    private static final String KAKAO_ID = "990000000123";
    private static final String COOKIE = "JieonaenCookie";
    private static final List<String> SECRETS = List.of(LINK, SEARCH, encode(SEARCH), TITLE, NICKNAME, encode(NICKNAME),
            CODE, STATE, KAKAO_ID, COOKIE, "JIEONAEN-ADMIN-KEY", "127.0.0.1", "0:0:0:0:0:0:0:1");

    /** 이 시험의 서버에만 있다. X-Test-User에 적은 사용자의 세션을 만든다. */
    @TestConfiguration
    static class TestLogin {
        @Bean
        FilterRegistrationBean<Filter> testLogin() {
            var filter = new FilterRegistrationBean<Filter>((request, response, chain) -> {
                String user = ((HttpServletRequest) request).getHeader("X-Test-User");
                if (user != null) {
                    ((HttpServletRequest) request).getSession().setAttribute(
                            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                            new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(user, null, List.of())));
                }
                chain.doFilter(request, response);
            });
            filter.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
            return filter;
        }
    }

    @Container
    @ServiceConnection
    static final CopiedDb DB = new CopiedDb();

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    @LocalServerPort
    int port;

    final LogLines logs = new LogLines();

    final HttpClient client = HttpClient.newHttpClient();
    int member;
    int admin;

    @BeforeEach
    void 사용자() {
        logs.start();
        member = TestUsers.member(jdbc);
        admin = TestUsers.admin(jdbc);
    }

    @AfterEach
    void 새지_않았다() {
        client.shutdownNow();
        logs.stop();
        jdbc.execute("DROP TRIGGER IF EXISTS leak ON trips");
        jdbc.update("DELETE FROM trips");
        jdbc.update("DELETE FROM users");
        for (String secret : SECRETS) {
            assertThat(logs.text()).as("로그에 남은 값").doesNotContain(secret);
        }
    }

    @Test
    void 주소에_든_열쇠와_검색어와_머리말() throws Exception {
        var routes = new ArrayList<Object>();
        for (String path : List.of("/api/shared/" + LINK, "/api/invites/" + LINK, "/api/logs/" + LINK,
                "/API/SHARED/" + LINK, "/%61pi/shared/" + LINK, "/shared/" + LINK, "/api/shared/" + LINK + "/x/y",
                "/api/search?q=" + encode(SEARCH), "/api/places?q=" + encode(SEARCH), "/api/works?q=" + encode(SEARCH),
                "/works/" + LINK, "/api/works/" + LINK, "/api/works?page=" + LINK)) {
            var response = send(request(path).header("Referer", "http://localhost/shared/" + LINK)
                    .header("Cookie", "JSESSIONID=" + COOKIE).header("User-Agent", COOKIE));
            routes.add(logs.end(id(response)).get("route"));
        }
        assertThat(routes).startsWith("/api/shared/{key}", "/api/invites/{key}", "/api/logs/{key}")
                .contains("unmatched", "/api/search", "/api/places", "/api/works");
        var users = send(request("/api/admin/users?q=" + encode(NICKNAME)).header("X-Test-User", "" + admin));
        assertThat(users.statusCode()).isEqualTo(200);
        assertThat(logs.end(id(users))).containsEntry("route", "/api/admin/users").containsEntry("feature", "user");
    }

    @Test
    void 로그인하고_돌아온_주소와_카카오의_웹훅() throws Exception {
        for (String query : List.of("code=" + CODE + "&state=" + STATE, "error=" + CODE + "&state=" + STATE,
                "error=access_denied&error_description=" + CODE + "&state=" + STATE)) {
            var callback = send(request("/api/login/callback/kakao?" + query));
            assertThat(callback.statusCode()).isEqualTo(302);
            assertThat(logs.end(id(callback))).containsEntry("route", "/api/login/callback/*")
                    .containsEntry("feature", "user");
        }
        assertThat(logs.text()).contains("로그인 실패: authorization_request_not_found");
        var webhook = send(request("/api/kakao/unlinked?user_id=" + KAKAO_ID).header("Authorization", "KakaoAK " + CODE)
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(webhook.statusCode()).isEqualTo(401);
        assertThat(logs.of(id(webhook))).anySatisfy(line -> assertThat(line).containsEntry("level", "WARN"));
    }

    /** DB가 오류 글 자체에 값을 넣으면 logServerErrorDetail을 꺼도 남는다. 그래서 예외의 글을 아예 적지 않는다. */
    @Test
    void DB의_오류에_사용자가_쓴_글이_들어_있어도() throws Exception {
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION leak() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION '막았다: %', NEW.title USING ERRCODE = '23514', DETAIL = NEW.title; END $$""");
        jdbc.execute("CREATE TRIGGER leak BEFORE INSERT ON trips FOR EACH ROW EXECUTE FUNCTION leak()");
        // 시험이 헛돌지 않게, 예외의 글에 정말 들어 있는지 먼저 본다
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO trips (title, start_date, days) VALUES (?, '2027-01-30', 1)", TITLE)).hasMessageContaining(TITLE);

        var response = send(csrf(request("/api/trips"), "{\"title\":\"" + TITLE
                + "\",\"startDate\":\"2027-01-30\",\"endDate\":\"2027-01-31\"}").header("X-Test-User", "" + member));

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).doesNotContain(TITLE);
        assertThat(logs.end(id(response))).containsEntry("route", "/api/trips").containsEntry("feature", "trip")
                .containsEntry("result", "error");
        var errors = logs.errors(id(response));
        assertThat(errors).singleElement().satisfies(line -> assertThat(line)
                .containsEntry("errorCode", "23514").containsEntry("errorType", "org.postgresql.util.PSQLException"));
        assertThat(errors.getFirst().get("stack").toString()).contains("com.rethere.trip.TripController");
    }

    /** Hibernate는 예외를 던지기 전에 DB의 오류 글을 스스로 적는다. */
    @Test
    void JPA로_읽다가_난_DB의_오류() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> entities.createNativeQuery("SELECT CAST(:text AS integer)")
                .setParameter("text", TITLE).getSingleResult()).hasStackTraceContaining(TITLE);
        LoggerFactory.getLogger("시험").info("끝");
        assertThat(logs.text()).contains("\"message\":\"끝\"");
    }

    @Test
    void 읽을_수_없는_본문과_너무_긴_글() throws Exception {
        for (String body : List.of("{\"title\":\"" + TITLE + "\"", "{\"title\":\"" + TITLE + "\",\"startDate\":\"" + SEARCH + "\"}",
                "{\"title\":\"" + TITLE.repeat(200) + "\",\"startDate\":\"2027-01-30\",\"endDate\":\"2027-01-31\"}")) {
            var response = send(csrf(request("/api/trips"), body).header("X-Test-User", "" + member));
            assertThat(response.statusCode()).isEqualTo(400);
            logs.end(id(response));
        }
    }

    /** 요청과 상관없는 기록도 같은 모양이고, 예외의 글이 빠진다. */
    @Test
    void 다른_코드가_예외를_적어도() {
        LoggerFactory.getLogger("org.springframework.scheduling.support.TaskUtils").error("예약한 일이 실패했다",
                new IllegalStateException(TITLE, new RuntimeException(KAKAO_ID)));
        Map<String, Object> line = logs.all().stream().filter(l -> "예약한 일이 실패했다".equals(l.get("message")))
                .findFirst().orElseThrow();
        assertThat(line).containsEntry("message", "예약한 일이 실패했다").doesNotContainKey("requestId");
        assertThat(line.get("stack").toString()).startsWith("java.lang.IllegalStateException\n")
                .contains("Caused by: java.lang.RuntimeException");
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private static HttpRequest.Builder csrf(HttpRequest.Builder request, String body) {
        String token = "11111111-2222-4333-8444-555555555555";
        return request.header("Cookie", "XSRF-TOKEN=" + token).header("X-XSRF-TOKEN", token)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String id(HttpResponse<?> response) {
        return response.headers().firstValue(RequestLogFilter.HEADER).orElseThrow();
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
