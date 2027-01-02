package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.rethere.CopiedDb;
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
import java.util.Date;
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

/** 카카오, 네이버, 구글 대신 지어낸 서버를 두고 로그인을 처음부터 끝까지 해 본다. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
    "spring.security.oauth2.client.registration.kakao.client-id=fake-id",
    "spring.security.oauth2.client.registration.kakao.client-secret=fake-secret",
    "spring.security.oauth2.client.registration.google.client-id=fake-id",
    // 배포용 구성과 같다. 앞의 Caddy가 알려 준 사용자의 IP를 쓴다
    "server.forward-headers-strategy=native"})
@Testcontainers
class SocialLoginTest {

    @Container
    @ServiceConnection
    static final CopiedDb DB = new CopiedDb();

    static final AtomicReference<String> answer = new AtomicReference<>();
    static final AtomicReference<String> tokenRequest = new AtomicReference<>();
    static final AtomicReference<String> idToken = new AtomicReference<>("");
    static final RSAKey GOOGLE_KEY = googleKey();
    static final HttpServer COMPANY = fakeCompany();

    @DynamicPropertySource
    static void useFakeCompany(DynamicPropertyRegistry registry) {
        String base = "http://localhost:" + COMPANY.getAddress().getPort();
        for (String company : new String[] {"kakao", "naver", "google"}) {
            registry.add("spring.security.oauth2.client.provider." + company + ".token-uri", () -> base + "/token");
            registry.add("spring.security.oauth2.client.provider." + company + ".user-info-uri", () -> base + "/me");
        }
        registry.add("spring.security.oauth2.client.provider.google.jwk-set-uri", () -> base + "/keys");
    }

    @AfterAll
    static void stop() {
        COMPANY.stop(0);
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 이메일이_없어도_로그인되고_다시_로그인하면_같은_사람이다() throws Exception {
        answer.set("{\"id\":9007199254740993}");
        HttpClient first = browser();
        assertThat(location(login(first, "kakao"))).endsWith("/login/done");

        String me = get(first, "/api/me").body();
        assertThat(me).contains("\"joined\":false", "\"providers\":[\"KAKAO\"]");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM user_logins WHERE provider = 'KAKAO' AND provider_user_id = '9007199254740993'",
                Integer.class)).isEqualTo(1);
        // 카카오는 시크릿을 본문으로 받는다
        assertThat(tokenRequest.get()).contains("client_id=fake-id", "client_secret=fake-secret");

        HttpClient second = browser();
        login(second, "kakao");
        assertThat(get(second, "/api/me").body()).isEqualTo(me);

        answer.set("{\"id\":2}");
        HttpClient other = browser();
        login(other, "kakao");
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
    void 네이버의_회원_번호는_response_안에서_꺼낸다() throws Exception {
        answer.set("{\"resultcode\":\"00\",\"response\":{\"id\":\"naver-1\"}}");
        HttpClient first = browser();
        assertThat(location(login(first, "naver"))).endsWith("/login/done");
        String me = get(first, "/api/me").body();
        assertThat(me).contains("\"providers\":[\"NAVER\"]");
        assertThat(logins("NAVER", "naver-1")).isEqualTo(1);

        HttpClient second = browser();
        login(second, "naver");
        assertThat(get(second, "/api/me").body()).isEqualTo(me);
    }

    @Test
    void 구글은_이메일을_요청하지_않고_ID_토큰의_번호로_로그인한다() throws Exception {
        HttpClient http = browser();
        var url = UriComponentsBuilder.fromUriString(location(get(http, "/api/login/google"))).build().getQueryParams();
        assertThat(url.getFirst("scope")).isEqualTo("openid");

        idToken.set(googleToken("google-1", url.getFirst("nonce")));
        String state = url.getFirst("state");
        assertThat(location(get(http, "/api/login/callback/google?code=c&state=" + state))).endsWith("/login/done");
        assertThat(get(http, "/api/me").body()).contains("\"providers\":[\"GOOGLE\"]");
        assertThat(logins("GOOGLE", "google-1")).isEqualTo(1);
    }

    @Test
    void 구글_토큰이_이번_로그인의_것이_아니면_거절한다() throws Exception {
        HttpClient http = browser();
        String state = state(http, "google");
        idToken.set(googleToken("google-2", "다른 로그인의 nonce"));
        assertThat(location(get(http, "/api/login/callback/google?code=c&state=" + state))).endsWith("/login/done?failed");
        assertThat(get(http, "/api/me").statusCode()).isEqualTo(401);
        assertThat(logins("GOOGLE", "google-2")).isZero();
    }

    @Test
    void 회사가_다르면_번호가_같아도_다른_사람이다() throws Exception {
        answer.set("{\"id\":\"same\"}");
        HttpClient kakao = browser();
        login(kakao, "kakao");
        answer.set("{\"response\":{\"id\":\"same\"}}");
        HttpClient naver = browser();
        login(naver, "naver");
        assertThat(id(kakao)).isNotEqualTo(id(naver));
    }

    @Test
    void 회원_번호를_받지_못하면_로그인되지_않는다() throws Exception {
        answer.set("{\"response\":{}}");
        HttpClient http = browser();
        assertThat(location(login(http, "naver"))).endsWith("/login/done?failed");
        assertThat(get(http, "/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    void 정지한_계정은_로그인되지_않고_계정_번호를_알려준다() throws Exception {
        answer.set("{\"id\":5}");
        HttpClient http = browser();
        login(http, "kakao");
        String id = id(http);
        jdbc.update("UPDATE users SET blocked_at = now(), blocked_reason = '지어낸 까닭' WHERE id = ?", Integer.valueOf(id));

        // 이미 로그인한 곳도 바로 막힌다
        assertThat(get(http, "/api/me").statusCode()).isEqualTo(401);
        HttpClient again = browser();
        assertThat(location(login(again, "kakao"))).endsWith("/login/done?failed=blocked&account=" + id);
        assertThat(get(again, "/api/me").statusCode()).isEqualTo(401);

        jdbc.update("UPDATE users SET blocked_at = NULL, blocked_reason = NULL WHERE id = ?", Integer.valueOf(id));
        assertThat(location(login(again, "kakao"))).endsWith("/login/done");
        assertThat(id(again)).isEqualTo(id);
    }

    @Test
    void 취소하거나_state가_다르면_로그인되지_않는다() throws Exception {
        answer.set("{\"id\":3}");
        HttpClient cancelled = browser();
        String state = state(cancelled, "kakao");
        assertThat(location(get(cancelled, "/api/login/callback/kakao?error=access_denied&state=" + state)))
                .endsWith("/login/done?failed=cancelled");
        assertThat(get(cancelled, "/api/me").statusCode()).isEqualTo(401);

        HttpClient forged = browser();
        state(forged, "kakao");
        assertThat(location(get(forged, "/api/login/callback/kakao?code=c&state=other"))).endsWith("/login/done?failed");
        assertThat(get(forged, "/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    void 로그인하면_세션_번호가_바뀌고_쿠키는_HttpOnly다() throws Exception {
        answer.set("{\"id\":4}");
        HttpClient http = browser();
        String before = sessionCookie(get(http, "/api/login/kakao"));
        String after = sessionCookie(login(http, "kakao"));
        assertThat(after).contains("HttpOnly", "SameSite=Lax");
        assertThat(after.split(";")[0]).isNotEqualTo(before.split(";")[0]);
    }

    @Test
    void 관리자가_로그인하면_접속_기록에_남고_다른_회원은_남지_않는다() throws Exception {
        answer.set("{\"id\":300}");
        HttpClient http = browser();
        login(http, "kakao");
        int me = Integer.parseInt(id(http));
        String logs = "SELECT count(*) FROM admin_access_logs WHERE admin_id = ? AND action = '로그인' AND ip = '203.0.113.7'";
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_access_logs", Integer.class)).isZero();

        jdbc.update("UPDATE users SET nickname = '지어낸 관리자', role = 'ADMIN', joined_at = now(), friend_code = 'ADMIN300',"
                + " tag = 'ADM222' WHERE id = ?", me);
        HttpClient again = browser();
        again.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/login/callback/kakao?code=c&state="
                + state(again, "kakao"))).header("X-Forwarded-For", "203.0.113.7").build(), BodyHandlers.ofString());
        assertThat(jdbc.queryForObject(logs, Integer.class, me)).isOne();
    }

    @Test
    void 카카오에서_연결을_끊었어도_다시_로그인하면_돌아온다() throws Exception {
        answer.set("{\"id\":200}");
        HttpClient http = browser();
        login(http, "kakao");
        String me = id(http);
        jdbc.update("UPDATE users SET unlinked_at = now() WHERE id = ?", Integer.valueOf(me));
        assertThat(get(http, "/api/me").statusCode()).isEqualTo(401);

        HttpClient again = browser();
        login(again, "kakao");
        assertThat(id(again)).isEqualTo(me);
        assertThat(jdbc.queryForObject("SELECT unlinked_at IS NULL FROM users WHERE id = ?", Boolean.class,
                Integer.valueOf(me))).isTrue();
    }

    private HttpResponse<String> login(HttpClient http, String company) throws Exception {
        return get(http, "/api/login/callback/" + company + "?code=c&state=" + state(http, company));
    }

    private String state(HttpClient http, String company) throws Exception {
        return UriComponentsBuilder.fromUriString(location(get(http, "/api/login/" + company))).build()
                .getQueryParams().getFirst("state");
    }

    private String id(HttpClient http) throws Exception {
        return get(http, "/api/me").body().replaceAll(".*\"id\":(\\d+).*", "$1");
    }

    private int logins(String provider, String memberId) {
        return jdbc.queryForObject("SELECT count(*) FROM user_logins WHERE provider = ? AND provider_user_id = ?",
                Integer.class, provider, memberId);
    }

    private static RSAKey googleKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("fake").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String googleToken(String memberId, String nonce) throws JOSEException {
        var token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("fake").build(),
                new JWTClaimsSet.Builder().issuer("https://accounts.google.com").audience("fake-id").subject(memberId)
                        .claim("nonce", nonce).issueTime(new Date())
                        .expirationTime(new Date(System.currentTimeMillis() + 60_000)).build());
        token.sign(new RSASSASigner(GOOGLE_KEY));
        return token.serialize();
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

    private static HttpServer fakeCompany() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/token", exchange -> {
                tokenRequest.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                reply(exchange, "{\"access_token\":\"fake\",\"token_type\":\"bearer\",\"expires_in\":60,\"id_token\":\""
                        + idToken.get() + "\"}");
            });
            server.createContext("/me", exchange -> reply(exchange, answer.get()));
            server.createContext("/keys", exchange -> reply(exchange, new JWKSet(GOOGLE_KEY.toPublicJWK()).toString()));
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
