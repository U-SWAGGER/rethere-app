package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 카카오에서 직접 연결을 끊은 사람. 다시 로그인하는 것은 SocialLoginTest가 본다. */
@SpringBootTest(properties = "rethere.kakao-admin-key=fake-admin-key")
@AutoConfigureMockMvc
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class KakaoWebhookTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    UnlinkedCleaner cleaner;

    int me;
    String memberId;

    @BeforeEach
    void 카카오로_가입한_사람() {
        me = TestUsers.member(jdbc);
        memberId = "90071992547" + me;
        jdbc.update("INSERT INTO user_logins (provider, provider_user_id, user_id) VALUES ('KAKAO', ?, ?)", memberId, me);
    }

    @Test
    void 끊은_때를_적고_로그인을_풀지만_바로_지우지_않는다() throws Exception {
        mvc.perform(get("/api/me").with(TestUsers.login(me))).andExpect(status().isOk());

        webhook("KakaoAK fake-admin-key", memberId, 200);

        assertThat(unlinked()).isTrue();
        mvc.perform(get("/api/me").with(TestUsers.login(me))).andExpect(status().isUnauthorized());
        // 다시 와도 처음 끊은 때부터 센다
        jdbc.update("UPDATE users SET unlinked_at = now() - interval '14 days' WHERE id = ?", me);
        webhook("KakaoAK fake-admin-key", memberId, 200);
        assertThat(jdbc.queryForObject("SELECT unlinked_at < now() - interval '13 days' FROM users WHERE id = ?",
                Boolean.class, me)).isTrue();
        cleaner.clean();
        assertThat(exists()).isTrue();
    }

    @Test
    void 키가_다르면_받지_않고_없는_사람은_200이다(CapturedOutput output) throws Exception {
        webhook("KakaoAK wrong", memberId, 401);
        webhook("KakaoAK ", memberId, 401);
        mvc.perform(post(KakaoWebhookController.PATH).param("user_id", memberId)).andExpect(status().isUnauthorized());
        assertThat(unlinked()).isFalse();

        webhook("KakaoAK fake-admin-key", "1", 200);
        assertThat(output.getAll()).doesNotContain("fake-admin-key", memberId);
    }

    @Test
    void 다른_회사의_같은_번호와_다른_로그인이_남은_사람은_그대로다() throws Exception {
        int other = TestUsers.member(jdbc);
        jdbc.update("INSERT INTO user_logins (provider, provider_user_id, user_id) VALUES ('NAVER', ?, ?)", "77" + other, other);
        webhook("KakaoAK fake-admin-key", "77" + other, 200);
        assertThat(jdbc.queryForObject("SELECT unlinked_at IS NULL FROM users WHERE id = ?", Boolean.class, other)).isTrue();

        jdbc.update("INSERT INTO user_logins (provider, provider_user_id, user_id) VALUES ('GOOGLE', ?, ?)", "g" + me, me);
        webhook("KakaoAK fake-admin-key", memberId, 200);
        assertThat(unlinked()).isFalse();
    }

    @Test
    void 십오일이_지나면_탈퇴시키고_정지한_계정은_1년_뒤다() {
        unlink("15 days");
        int blocked = me;
        jdbc.update("UPDATE users SET blocked_at = now(), blocked_reason = '지어낸 까닭', unlinked_at = now() - interval '364 days'"
                + " WHERE id = ?", blocked);
        카카오로_가입한_사람();
        unlink("14 days 23 hours");
        int recent = me;
        카카오로_가입한_사람();
        unlink("15 days");

        cleaner.clean();

        assertThat(exists()).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_logins WHERE user_id = ?", Integer.class, me)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id IN (?, ?)", Integer.class, blocked, recent))
                .isEqualTo(2);

        me = blocked;
        unlink("1 year");
        cleaner.clean();
        assertThat(exists()).isFalse();
    }

    @Test
    void 정지를_풀면_그때부터_15일을_센다() throws Exception {
        unlink("100 days");
        jdbc.update("UPDATE users SET blocked_at = now(), blocked_reason = '지어낸 까닭' WHERE id = ?", me);

        mvc.perform(post("/api/admin/users/" + me + "/unblock").with(TestUsers.login(TestUsers.admin(jdbc))).with(csrf()))
                .andExpect(status().isNoContent());

        cleaner.clean();
        assertThat(exists()).isTrue();
        assertThat(unlinked()).isTrue();
    }

    @Test
    void 지우려는_순간_다시_로그인했으면_지우지_않는다() throws Exception {
        unlink("15 days");
        CompletableFuture<Void> cleaning = new CompletableFuture<>();
        transaction.executeWithoutResult(tx -> {
            // 로그인이 먼저 줄을 잡았고 아직 저장하지 않았다
            jdbc.update("UPDATE users SET unlinked_at = NULL WHERE id = ?", me);
            Thread.ofVirtual().start(() -> {
                try {
                    cleaner.clean();
                    cleaning.complete(null);
                } catch (Throwable e) {
                    cleaning.completeExceptionally(e);
                }
            });
            waitForLock();
        });
        cleaning.get(10, TimeUnit.SECONDS);

        assertThat(exists()).isTrue();
    }

    private void webhook(String key, String id, int expected) throws Exception {
        mvc.perform(post(KakaoWebhookController.PATH).header("Authorization", key).param("app_id", "1")
                .param("user_id", id).param("referrer_type", "UNLINK_FROM_APPS")).andExpect(status().is(expected));
    }

    private void unlink(String ago) {
        jdbc.update("UPDATE users SET unlinked_at = now() - ?::interval WHERE id = ?", ago, me);
    }

    private boolean unlinked() {
        return jdbc.queryForObject("SELECT unlinked_at IS NOT NULL FROM users WHERE id = ?", Boolean.class, me);
    }

    private boolean exists() {
        return jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM users WHERE id = ?)", Boolean.class, me);
    }

    private void waitForLock() {
        try {
            for (int i = 0; i < 100; i++) {
                if (jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE wait_event_type = 'Lock')",
                        Boolean.class)) {
                    return;
                }
                Thread.sleep(50);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        throw new AssertionError("잠금을 기다리는 연결이 없다");
    }
}
