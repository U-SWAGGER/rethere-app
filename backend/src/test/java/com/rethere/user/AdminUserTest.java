package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 계정 정지, 해제, 지우기. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class AdminUserTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entityManager;

    int admin;
    int member;

    @BeforeEach
    void 사람() {
        admin = TestUsers.admin(jdbc);
        member = TestUsers.member(jdbc);
    }

    @Test
    void 정지하면_로그인해_있어도_막히고_풀면_다시_쓴다() throws Exception {
        block(member, "광고를 되풀이함").andExpect(status().isNoContent());

        mvc.perform(get("/api/me").with(TestUsers.login(member))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/trips").with(TestUsers.login(member))).andExpect(status().isUnauthorized());
        // 누구나 보는 것은 그대로 본다
        mvc.perform(get("/api/works").with(TestUsers.login(member))).andExpect(status().isOk());

        unblock(member).andExpect(status().isNoContent());
        mvc.perform(get("/api/trips").with(TestUsers.login(member))).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT blocked_reason FROM users WHERE id = ?", String.class, member)).isNull();
    }

    @Test
    void 누가_언제_했는지_남기고_까닭은_이력에_남기지_않는다() throws Exception {
        block(member, "지어낸 까닭");
        unblock(member);

        assertThat(jdbc.queryForList("SELECT old_value IS NULL FROM change_logs WHERE table_name = 'users'"
                + " AND column_name = 'blocked_at' AND row_id = ? AND user_id = ? ORDER BY id", Boolean.class, member, admin))
                .containsExactly(true, false);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM change_logs WHERE concat(old_value, new_value) LIKE '%지어낸 까닭%'",
                Integer.class)).isZero();
    }

    @Test
    void 관리자만_보고_정지한다() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/users").with(TestUsers.login(member))).andExpect(status().isForbidden());
        send(member, "/" + admin + "/block", "{\"reason\":\"지어낸 까닭\"}").andExpect(status().isForbidden());
        send(member, "/" + member + "/unblock", "{}").andExpect(status().isForbidden());
    }

    @Test
    void 관리자와_이미_정지한_계정은_409이고_없는_계정은_404다() throws Exception {
        block(admin, "지어낸 까닭").andExpect(status().isConflict());
        block(TestUsers.admin(jdbc), "지어낸 까닭").andExpect(status().isConflict());
        unblock(member).andExpect(status().isConflict());
        block(member, "지어낸 까닭").andExpect(status().isNoContent());
        block(member, "지어낸 까닭").andExpect(status().isConflict());
        block(-1, "지어낸 까닭").andExpect(status().isNotFound());
        block(TestUsers.notJoined(jdbc), "지어낸 까닭").andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"reason\":\"  \"}", "{\"reason\":\"\u200b\"}", "{\"reason\":\"가\\n나\"}"})
    void 까닭이_없거나_한_줄이_아니면_400이다(String body) throws Exception {
        send(admin, "/" + member + "/block", body).andExpect(status().isBadRequest());
        block(member, "가".repeat(201)).andExpect(status().isBadRequest());
        block(member, "가".repeat(200)).andExpect(status().isNoContent());
    }

    @Test
    void 찾는_말이_없으면_정지한_계정만_있으면_번호와_이름으로_찾는다() throws Exception {
        int other = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = 'Abc%유수' WHERE id = ?", other);
        block(member, "지어낸 까닭");

        list("").andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(member))
                .andExpect(jsonPath("$[0].blockedReason").value("지어낸 까닭"));
        list("bC%").andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(other))
                .andExpect(jsonPath("$[0].blockedAt").value((Object) null));
        list(" " + other + " ").andExpect(jsonPath("$[0].id").value(other));
        list("없는 이름").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void 정지한_계정은_탈퇴한_것처럼_지우고_누가_지웠는지_남긴다() throws Exception {
        jdbc.update("INSERT INTO user_logins VALUES ('KAKAO', ?, ?)", "k" + member, member);
        jdbc.update("INSERT INTO user_consents VALUES (?, 'TERMS', now())", member);
        block(member, "지어낸 까닭");

        remove(admin, member).andExpect(status().isNoContent());

        for (String table : new String[] {"users WHERE id", "user_logins WHERE user_id", "user_consents WHERE user_id"}) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " = ?", Integer.class, member)).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM change_logs WHERE table_name = 'users'"
                + " AND column_name = 'deleted_at' AND row_id = ? AND user_id = ?", Integer.class, member, admin)).isOne();
        remove(admin, member).andExpect(status().isNotFound());
    }

    @Test
    void 정지하지_않은_계정과_관리자는_지우지_못하고_관리자만_지운다() throws Exception {
        remove(admin, member).andExpect(status().isConflict());
        remove(admin, admin).andExpect(status().isConflict());
        remove(admin, TestUsers.notJoined(jdbc)).andExpect(status().isNotFound());
        block(member, "지어낸 까닭");
        remove(TestUsers.member(jdbc), member).andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id IN (?, ?)", Integer.class, admin, member))
                .isEqualTo(2);
    }

    private ResultActions remove(int user, int id) throws Exception {
        ResultActions result = mvc.perform(delete("/api/admin/users/" + id).with(TestUsers.login(user)).with(csrf()));
        entityManager.clear();
        return result;
    }

    private ResultActions list(String q) throws Exception {
        return mvc.perform(get("/api/admin/users").param("q", q).with(TestUsers.login(admin))).andExpect(status().isOk());
    }

    private ResultActions block(int id, String reason) throws Exception {
        return send(admin, "/" + id + "/block", "{\"reason\":\"" + reason + "\"}");
    }

    private ResultActions unblock(int id) throws Exception {
        return send(admin, "/" + id + "/unblock", "{}");
    }

    /** 시험은 한 트랜잭션이라 JPA가 읽어 둔 값이 남는다. 실제 요청은 매번 새로 읽는다. */
    private ResultActions send(int user, String path, String body) throws Exception {
        ResultActions result = mvc.perform(post("/api/admin/users" + path).with(TestUsers.login(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
        entityManager.clear();
        return result;
    }
}
