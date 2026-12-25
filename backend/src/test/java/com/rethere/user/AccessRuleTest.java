package com.rethere.user;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 로그인했는지, 가입을 끝냈는지, 관리자인지에 따라 거절되는지 본다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
@Import(AccessRuleTest.Probe.class)
class AccessRuleTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entityManager;

    /** 규칙만 보려고 만든 시험용 API */
    @RestController
    static class Probe {
        @RequestMapping({"/api/probe", "/api/admin/probe"})
        String probe() {
            return "ok";
        }
    }

    @Test
    void 로그인하지_않으면_401이다() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/probe")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/probe")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void 가입을_끝내지_않은_사람은_내_정보만_본다() throws Exception {
        int id = TestUsers.notJoined(jdbc);

        mvc.perform(get("/api/me").with(TestUsers.login(id))).andExpect(status().isOk()).andExpect(content().json(
                "{\"id\":%d,\"nickname\":null,\"joined\":false,\"admin\":false}".formatted(id)));
        mvc.perform(get("/api/probe").with(TestUsers.login(id))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/probe").with(TestUsers.login(id))).andExpect(status().isForbidden());
    }

    @Test
    void 회원은_관리자_API를_부를_수_없다() throws Exception {
        int id = TestUsers.member(jdbc);

        mvc.perform(get("/api/me").with(TestUsers.login(id))).andExpect(content().json(
                "{\"id\":%d,\"nickname\":\"지어낸 회원\",\"joined\":true,\"admin\":false}".formatted(id)));
        mvc.perform(get("/api/probe").with(TestUsers.login(id))).andExpect(status().isOk());
        mvc.perform(get("/api/admin/probe").with(TestUsers.login(id))).andExpect(status().isForbidden());
    }

    @Test
    void 관리자_권한을_거두면_로그인해_있어도_바로_막힌다() throws Exception {
        int id = TestUsers.admin(jdbc);
        mvc.perform(get("/api/admin/probe").with(TestUsers.login(id))).andExpect(status().isOk());

        jdbc.update("UPDATE users SET role = 'USER' WHERE id = ?", id);
        // 시험은 한 트랜잭션이라 JPA가 읽어 둔 값이 남는다. 실제 요청은 매번 새로 읽는다
        entityManager.clear();
        mvc.perform(get("/api/admin/probe").with(TestUsers.login(id))).andExpect(status().isForbidden());
    }

    @Test
    void 탈퇴해서_없는_사용자의_로그인은_401이다() throws Exception {
        mvc.perform(get("/api/me").with(TestUsers.login(-1))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/probe").with(TestUsers.login(-1))).andExpect(status().isUnauthorized());
    }

    @Test
    void CSRF_토큰이_없는_POST는_막는다() throws Exception {
        int id = TestUsers.member(jdbc);

        mvc.perform(post("/api/probe").with(TestUsers.login(id))).andExpect(status().isForbidden());
        mvc.perform(post("/api/probe").with(TestUsers.login(id)).with(csrf())).andExpect(status().isOk());
    }
}
