package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.apache.catalina.Context;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 진짜 서버에 쿠키를 보내서 세션과 로그아웃을 본다. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Testcontainers
class SessionTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    WebServerApplicationContext server;

    final HttpClient http = HttpClient.newHttpClient();

    @Test
    void 로그아웃하면_이전_쿠키로는_내_정보를_볼_수_없다() throws Exception {
        String session = "JSESSIONID=" + loginSession(TestUsers.member(jdbc));
        HttpResponse<String> me = send("GET", "/api/me", session, null);
        assertThat(me.statusCode()).isEqualTo(200);
        String csrf = me.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith("XSRF-TOKEN="))
                .findFirst().orElseThrow().split("[=;]")[1];

        // 다른 사이트는 토큰을 모르므로 로그아웃도 시키지 못한다
        assertThat(send("POST", "/api/logout", session, null).statusCode()).isEqualTo(403);
        assertThat(send("GET", "/api/me", session, null).statusCode()).isEqualTo(200);

        assertThat(send("POST", "/api/logout", session + "; XSRF-TOKEN=" + csrf, csrf).statusCode()).isEqualTo(204);
        assertThat(send("GET", "/api/me", session, null).statusCode()).isEqualTo(401);
    }

    @Test
    void 탈퇴하면_이_기기와_다른_기기의_쿠키로_모두_401이다() throws Exception {
        int user = TestUsers.member(jdbc);
        String here = "JSESSIONID=" + loginSession(user);
        String elsewhere = "JSESSIONID=" + loginSession(user);
        String csrf = send("GET", "/api/me", here, null).headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("XSRF-TOKEN=")).findFirst().orElseThrow().split("[=;]")[1];

        assertThat(send("DELETE", "/api/me", here + "; XSRF-TOKEN=" + csrf, csrf).statusCode()).isEqualTo(204);

        assertThat(tomcat().getManager().findSession(here.substring("JSESSIONID=".length()))).isNull();
        assertThat(send("GET", "/api/me", here, null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/api/me", elsewhere, null).statusCode()).isEqualTo(401);
    }

    @Test
    void 세션_쿠키는_HttpOnly이고_로그인하지_않은_사람에게는_만들지_않는다() throws Exception {
        assertThat(tomcat().getServletContext().getSessionCookieConfig().isHttpOnly()).isTrue();
        assertThat(send("GET", "/api/me", "", null).headers().allValues("Set-Cookie"))
                .noneMatch(c -> c.startsWith("JSESSIONID="));
    }

    @Test
    void 없는_주소는_401이_아니라_404다() throws Exception {
        String session = "JSESSIONID=" + loginSession(TestUsers.member(jdbc));
        assertThat(send("GET", "/api/none", session, null).statusCode()).isEqualTo(404);
    }

    /** 임시 로그인 API를 만들지 않으려고 서버의 세션 저장소에 직접 넣는다. */
    private String loginSession(int userId) {
        var session = tomcat().getManager().createSession(null);
        session.getSession().setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(
                        String.valueOf(userId), null, AuthorityUtils.NO_AUTHORITIES)));
        return session.getId();
    }

    private Context tomcat() {
        return (Context) ((TomcatWebServer) server.getWebServer()).getTomcat().getHost().findChildren()[0];
    }

    private HttpResponse<String> send(String method, String path, String cookie, String csrf) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.getWebServer().getPort() + path))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (!cookie.isEmpty()) {
            request.header("Cookie", cookie);
        }
        if (csrf != null) {
            request.header("X-XSRF-TOKEN", csrf);
        }
        return http.send(request.build(), BodyHandlers.ofString());
    }
}
