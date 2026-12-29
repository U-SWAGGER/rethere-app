package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** 이용 기록 분석(#199). */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class ScreenVisitTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 동의한_사람의_방문만_날짜와_화면마다_센다() throws Exception {
        int me = TestUsers.member(jdbc);
        int other = TestUsers.member(jdbc);
        agree(me).andExpect(status().isNoContent());

        visit(me, "WORK").andExpect(status().isNoContent());
        visit(me, "WORK").andExpect(status().isNoContent());
        visit(me, "MAP").andExpect(status().isNoContent());
        // 동의하지 않은 사람에게도 똑같이 답하고, 세지는 않는다
        visit(other, "WORK").andExpect(status().isNoContent());

        assertThat(jdbc.queryForList("SELECT screen || ' ' || visits FROM screen_visits"
                + " WHERE day = (now() AT TIME ZONE 'Asia/Seoul')::date ORDER BY screen", String.class))
                .containsExactly("MAP 1", "WORK 2");
        assertThat(total()).isEqualTo(3);
    }

    @Test
    void 끄면_그때부터_세지_않고_다시_켜면_센다() throws Exception {
        int me = TestUsers.member(jdbc);
        assertConsent(me, false);
        agree(me);
        assertConsent(me, true);
        visit(me, "HOME");

        cancel(me).andExpect(status().isNoContent());
        // 이미 껐어도 같다
        cancel(me).andExpect(status().isNoContent());
        assertConsent(me, false);
        visit(me, "HOME").andExpect(status().isNoContent());
        assertThat(total()).isEqualTo(1);

        agree(me);
        visit(me, "HOME");
        assertThat(total()).isEqualTo(2);
    }

    @Test
    void 두_번_동의해도_처음_때가_남고_끄면_다른_동의는_남는다() throws Exception {
        int me = TestUsers.member(jdbc);
        mvc.perform(put("/api/me/map-consent").with(TestUsers.login(me)).with(csrf()));
        agree(me);
        jdbc.update("UPDATE user_consents SET agreed_at = TIMESTAMPTZ '2026-01-02 00:00Z' WHERE user_id = ?", me);
        agree(me).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_consents WHERE user_id = ?"
                + " AND agreed_at = TIMESTAMPTZ '2026-01-02 00:00Z'", Integer.class, me)).isEqualTo(2);

        cancel(me);

        assertThat(jdbc.queryForList("SELECT item FROM user_consents WHERE user_id = ?", String.class, me))
                .containsExactly("NAVER_MAP");
    }

    /** 누구인지, 어느 주소였는지 적을 칸이 없어야 한다. 칸을 더하면 처리방침도 함께 고친다. */
    @Test
    void 날짜와_화면과_수_말고는_남기지_않는다() {
        assertThat(jdbc.queryForList("SELECT column_name FROM information_schema.columns"
                + " WHERE table_name = 'screen_visits'", String.class)).containsExactlyInAnyOrder("day", "screen", "visits");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"screen\":null}", "{\"screen\":\"/logs/지어낸-키\"}", "{\"screen\":\"ADMIN\"}"})
    void 정해_둔_화면의_종류가_아니면_400이고_세지_않는다(String body) throws Exception {
        int me = TestUsers.member(jdbc);
        agree(me);
        send(me, body).andExpect(status().isBadRequest());
        assertThat(total()).isZero();
    }

    @Test
    void 관리자는_본_적_없는_화면까지_기간마다_본다() throws Exception {
        int admin = TestUsers.admin(jdbc);
        agree(TestUsers.member(jdbc));
        jdbc.update("INSERT INTO screen_visits SELECT (now() AT TIME ZONE 'Asia/Seoul')::date - ago, 'MAP', n FROM"
                + " (VALUES (0, 1), (6, 2), (7, 4), (29, 8), (30, 16), (89, 32), (90, 64)) t (ago, n)");
        jdbc.update("INSERT INTO screen_visits VALUES ((now() AT TIME ZONE 'Asia/Seoul')::date, 'HELP', 3)");

        mvc.perform(get("/api/admin/visits").with(TestUsers.login(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.agreed").value(1))
                .andExpect(jsonPath("$.screens", hasSize(Screen.values().length)))
                .andExpect(jsonPath("$.screens[0].screen").value("MAP"))
                .andExpect(jsonPath("$.screens[0].days7").value(3))
                .andExpect(jsonPath("$.screens[0].days30").value(15))
                .andExpect(jsonPath("$.screens[0].days90").value(63))
                .andExpect(jsonPath("$.screens[1].screen").value("HELP"))
                .andExpect(jsonPath("$.screens[2].screen").value("HOME"))
                .andExpect(jsonPath("$.screens[2].days90").value(0));
    }

    @Test
    void 가입한_사람만_보내고_관리자만_본다() throws Exception {
        mvc.perform(post("/api/visits").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"screen\":\"HOME\"}")).andExpect(status().isUnauthorized());
        int notJoined = TestUsers.notJoined(jdbc);
        visit(notJoined, "HOME").andExpect(status().isForbidden());
        agree(notJoined).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/visits")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/visits").with(TestUsers.login(TestUsers.member(jdbc))))
                .andExpect(status().isForbidden());
    }

    private ResultActions agree(int id) throws Exception {
        return mvc.perform(put("/api/me/usage-consent").with(TestUsers.login(id)).with(csrf()));
    }

    private ResultActions cancel(int id) throws Exception {
        return mvc.perform(delete("/api/me/usage-consent").with(TestUsers.login(id)).with(csrf()));
    }

    private ResultActions visit(int id, String screen) throws Exception {
        return send(id, "{\"screen\":\"" + screen + "\"}");
    }

    private ResultActions send(int id, String body) throws Exception {
        return mvc.perform(post("/api/visits").with(TestUsers.login(id)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void assertConsent(int id, boolean expected) throws Exception {
        mvc.perform(get("/api/me").with(TestUsers.login(id))).andExpect(jsonPath("$.usageConsent").value(expected));
    }

    private int total() {
        return jdbc.queryForObject("SELECT COALESCE(sum(visits), 0) FROM screen_visits", Integer.class);
    }
}
