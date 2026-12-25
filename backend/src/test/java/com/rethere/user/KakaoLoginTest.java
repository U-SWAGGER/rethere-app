package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.CookieManager;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.UriComponentsBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 카카오 대신 지어낸 서버를 두고 로그인을 처음부터 끝까지 해 본다. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
    "spring.security.oauth2.client.registration.kakao.client-id=fake-id",
    "spring.security.oauth2.client.registration.kakao.client-secret=fake-secret"})
@Testcontainers
class KakaoLoginTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    static final AtomicReference<String> kakaoUser = new AtomicReference<>();
    static final AtomicReference<String> tokenRequest = new AtomicReference<>();
    static final HttpServer KAKAO = fakeKakao();

    @DynamicPropertySource
    static void useFakeKakao(DynamicPropertyRegistry registry) {
        String base = "http://localhost:" + KAKAO.getAddress().getPort();
        registry.add("spring.security.oauth2.client.provider.kakao.token-uri", () -> base + "/token");
        registry.add("spring.security.oauth2.client.provider.kakao.user-info-uri", () -> base + "/me");
    }

    @AfterAll
    static void stop() {
        KAKAO.stop(0);
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 이메일이_없어도_로그인되고_다시_로그인하면_같은_사람이다() throws Exception {
        kakaoUser.set("{\"id\":9007199254740993}");
        HttpClient first = browser();
        assertThat(location(login(first))).endsWith("/login/done");

        String me = get(first, "/api/me").body();
        assertThat(me).contains("\"joined\":false", "\"providers\":[\"KAKAO\"]");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM user_logins WHERE provider = 'KAKAO' AND provider_user_id = '9007199254740993'",
                Integer.class)).isEqualTo(1);
        // 카카오는 시크릿을 본문으로 받는다
        assertThat(tokenRequest.get()).contains("client_id=fake-id", "client_secret=fake-secret");

        HttpClient second = browser();
        login(second);
        assertThat(get(second, "/api/me").body()).isEqualTo(me);

        kakaoUser.set("{\"id\":2}");
        HttpClient other = browser();
        login(other);
        assertThat(get(other, "/api/me").body()).isNotEqualTo(me);
    }

    @Test
    void 카카오에_동의항목을_요청하지_않고_우리_주소로_돌아온다() throws Exception {
        var url = UriComponentsBuilder.fromUriString(location(get(browser(), "/api/login/kakao"))).build();
        assertThat(url.getHost()).isEqualTo("kauth.kakao.com");
        assertThat(url.getQueryParams()).containsKey("state").doesNotContainKey("scope");
        assertThat(url.getQueryParams().getFirst("redirect_uri"))
                .isEqualTo("http://localhost:" + port + "/api/login/callback/kakao");
    }

    @Test
    void 취소하거나_state가_다르면_로그인되지_않는다() throws Exception {
        kakaoUser.set("{\"id\":3}");
        HttpClient cancelled = browser();
        String state = state(cancelled);
        assertThat(location(get(cancelled, "/api/login/callback/kakao?error=access_denied&state=" + state)))
                .endsWith("/login/done?failed");
        assertThat(get(cancelled, "/api/me").statusCode()).isEqualTo(401);

        HttpClient forged = browser();
        state(forged);
        assertThat(location(get(forged, "/api/login/callback/kakao?code=c&state=other"))).endsWith("/login/done?failed");
        assertThat(get(forged, "/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    void 로그인하면_세션_번호가_바뀌고_쿠키는_HttpOnly다() throws Exception {
        kakaoUser.set("{\"id\":4}");
        HttpClient http = browser();
        String before = sessionCookie(get(http, "/api/login/kakao"));
        String after = sessionCookie(login(http));
        assertThat(after).contains("HttpOnly", "SameSite=Lax");
        assertThat(after.split(";")[0]).isNotEqualTo(before.split(";")[0]);
    }

    private HttpResponse<String> login(HttpClient http) throws Exception {
        return get(http, "/api/login/callback/kakao?code=c&state=" + state(http));
    }

    private String state(HttpClient http) throws Exception {
        return UriComponentsBuilder.fromUriString(location(get(http, "/api/login/kakao"))).build()
                .getQueryParams().getFirst("state");
    }

    private static HttpClient browser() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    private HttpResponse<String> get(HttpClient http, String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                BodyHandlers.ofString());
    }

    private static String location(HttpResponse<?> response) {
        return response.headers().firstValue("Location").orElseThrow();
    }

    private static String sessionCookie(HttpResponse<?> response) {
        return response.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith("JSESSIONID="))
                .findFirst().orElseThrow();
    }

    private static HttpServer fakeKakao() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/token", exchange -> {
                tokenRequest.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                reply(exchange, "{\"access_token\":\"fake\",\"token_type\":\"bearer\",\"expires_in\":60}");
            });
            server.createContext("/me", exchange -> reply(exchange, kakaoUser.get()));
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void reply(com.sun.net.httpserver.HttpExchange exchange, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
