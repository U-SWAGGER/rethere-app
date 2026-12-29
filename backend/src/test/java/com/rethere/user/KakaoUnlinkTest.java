package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 카카오 대신 지어낸 서버를 두고 탈퇴한다. 키가 없을 때는 WithdrawalTest가 본다. */
@SpringBootTest(properties = "rethere.kakao-admin-key=fake-admin-key")
@AutoConfigureMockMvc
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class KakaoUnlinkTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    record Call(String method, String key, String body) {
    }

    static final List<Call> calls = new CopyOnWriteArrayList<>();
    static volatile int status;
    static volatile String answer;
    /** null이 아니면 열릴 때까지 답하지 않는다. */
    static volatile CountDownLatch hold;
    static final HttpServer KAKAO = fakeKakao();

    @DynamicPropertySource
    static void useFakeKakao(DynamicPropertyRegistry registry) {
        registry.add("rethere.kakao-unlink-uri", () -> "http://localhost:" + KAKAO.getAddress().getPort() + "/unlink");
    }

    @AfterAll
    static void stop() {
        KAKAO.stop(0);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoSpyBean
    Withdrawal withdrawal;

    int me;
    String memberId;

    @BeforeEach
    void 카카오로_가입한_사람() {
        me = TestUsers.member(jdbc);
        memberId = "90071992547" + me;
        login("KAKAO", memberId);
        calls.clear();
        answer(200, "{\"id\":" + memberId + "}");
    }

    @Test
    void 탈퇴하면_연결을_한_번_끊는다() throws Exception {
        withdraw(204);

        assertThat(calls).containsExactly(
                new Call("POST", "KakaoAK fake-admin-key", "target_id_type=user_id&target_id=" + memberId));
        assertThat(exists()).isFalse();
    }

    @Test
    void 네이버와_구글로_가입한_사람은_카카오를_부르지_않는다() throws Exception {
        jdbc.update("DELETE FROM user_logins WHERE user_id = ?", me);
        login("NAVER", "n" + me);
        login("GOOGLE", "g" + me);

        withdraw(204);

        assertThat(calls).isEmpty();
        assertThat(exists()).isFalse();
    }

    @Test
    void 카카오가_실패하면_아무것도_지우지_않고_다시_누르면_된다(CapturedOutput output) throws Exception {
        answer(401, "{\"msg\":\"지어낸 오류 " + memberId + "\",\"code\":-401}");
        withdraw(502);
        answer(503, "<html>점검</html>");
        withdraw(502);
        assertThat(exists()).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_logins WHERE user_id = ?", Integer.class, me)).isOne();
        // 까닭은 남기고 키와 회원 번호는 남기지 않는다
        assertThat(output.getAll()).contains("상태 401, 코드 -401", "상태 503, 코드 없음")
                .doesNotContain("fake-admin-key", memberId);

        answer(200, "{\"id\":" + memberId + "}");
        withdraw(204);
        assertThat(exists()).isFalse();
    }

    @Test
    void 카카오가_답하지_않으면_기다리다_멈춘다(CapturedOutput output) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        hold = latch;
        try {
            withdraw(502);
        } finally {
            hold = null;
            latch.countDown();
        }
        assertThat(exists()).isTrue();
        assertThat(output.getAll()).contains("답을 받지 못했다").doesNotContain("fake-admin-key", memberId);
    }

    @Test
    void 연결을_끊은_뒤_409로_멈췄어도_다시_누르면_탈퇴된다() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT)).doCallRealMethod().when(withdrawal).withdraw(me);
        withdraw(409);
        assertThat(exists()).isTrue();

        answer(400, "{\"msg\":\"NotRegisteredUserException\",\"code\":-101}");
        withdraw(204);
        assertThat(exists()).isFalse();
    }

    @Test
    void 관리자가_정지한_계정을_지울_때도_끊는다() throws Exception {
        var remove = delete("/api/admin/users/" + me).with(TestUsers.login(TestUsers.admin(jdbc))).with(csrf());
        // 정지하지 않은 계정은 지우지 않으므로 연결도 끊지 않는다
        mvc.perform(remove).andExpect(status().isConflict());
        assertThat(calls).isEmpty();
        jdbc.update("UPDATE users SET blocked_at = now(), blocked_reason = '지어낸 까닭' WHERE id = ?", me);

        answer(503, "");
        mvc.perform(remove).andExpect(status().isBadGateway());
        assertThat(exists()).isTrue();

        answer(200, "{\"id\":" + memberId + "}");
        mvc.perform(remove).andExpect(status().isNoContent());
        assertThat(exists()).isFalse();
    }

    private void withdraw(int expected) throws Exception {
        mvc.perform(delete("/api/me").with(TestUsers.login(me)).with(csrf())).andExpect(status().is(expected));
    }

    private void login(String provider, String id) {
        jdbc.update("INSERT INTO user_logins (provider, provider_user_id, user_id) VALUES (?, ?, ?)", provider, id, me);
    }

    private boolean exists() {
        return jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM users WHERE id = ?)", Boolean.class, me);
    }

    private static void answer(int newStatus, String json) {
        status = newStatus;
        answer = json;
    }

    private static HttpServer fakeKakao() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/unlink", exchange -> {
                calls.add(new Call(exchange.getRequestMethod(), exchange.getRequestHeaders().getFirst("Authorization"),
                        new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
                CountDownLatch latch = hold;
                if (latch != null) {
                    try {
                        latch.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                byte[] body = answer.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
