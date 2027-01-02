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

import com.rethere.SharedDb;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 이용 기록 분석(#199)과 로그인하지 않은 사람의 방문 수(#266). */
@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class ScreenVisitTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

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
    void 로그인하지_않은_방문은_날짜와_화면과_채널마다_따로_센다() throws Exception {
        guest("{\"screen\":\"HOME\",\"channel\":\"THREADS\"}").andExpect(status().isNoContent());
        guest("{\"screen\":\"HOME\",\"channel\":\"THREADS\"}").andExpect(status().isNoContent());
        guest("{\"screen\":\"WORK\"}").andExpect(status().isNoContent());

        assertThat(guests()).containsExactly("HOME THREADS 2", "WORK NONE 1");
        assertThat(total()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"screen\":\"HOME\",\"channel\":\"지어낸 채널\"}", "{\"screen\":\"HOME\",\"channel\":\"threads\"}",
        "{\"screen\":\"HOME\",\"channel\":\"NONE\"}", "{\"screen\":\"/logs/지어낸-키\"}", "{}"})
    void 로그인하지_않아도_정해_둔_이름이_아니면_400이고_저장하지_않는다(String body) throws Exception {
        guest(body).andExpect(status().isBadRequest());
        assertThat(guests()).isEmpty();
    }

    @Test
    void 끈_회원과_가입하지_않은_사람과_정지한_사람은_어느_쪽에도_세지_않는다() throws Exception {
        int off = TestUsers.member(jdbc);
        int notJoined = TestUsers.notJoined(jdbc);
        int blocked = TestUsers.member(jdbc);
        agree(blocked);
        jdbc.update("UPDATE users SET blocked_at = now(), blocked_reason = '지어낸 까닭' WHERE id = ?", blocked);
        // 이 시험은 한 트랜잭션이라, 동의할 때 읽은 회원이 남아 있으면 정지한 것이 보이지 않는다. 서버는 요청마다 새로 읽는다
        entities.clear();

        for (int id : new int[] {off, notJoined, blocked}) {
            send(id, "{\"screen\":\"HOME\",\"channel\":\"THREADS\"}").andExpect(status().isNoContent());
        }

        assertThat(guests()).isEmpty();
        assertThat(total()).isZero();
    }

    /** 누구인지 적을 칸이 없어야 한다. 칸을 더하면 처리방침도 함께 고친다. */
    @Test
    void 로그인하지_않은_방문과_채널별_가입에도_누구인지_남기지_않는다() {
        assertThat(columns("guest_visits")).containsExactlyInAnyOrder("day", "screen", "channel", "visits");
        assertThat(columns("signup_counts")).containsExactlyInAnyOrder("week", "channel", "signups");
    }

    @Test
    void 다른_사이트가_대신_보낸_방문은_세지_않는다() throws Exception {
        mvc.perform(post("/api/visits").contentType(MediaType.APPLICATION_JSON).content("{\"screen\":\"HOME\"}"))
                .andExpect(status().isForbidden());
        assertThat(guests()).isEmpty();
    }

    @Test
    void 관리자는_로그인하지_않은_방문과_끝난_주의_채널별_가입을_본다() throws Exception {
        int admin = TestUsers.admin(jdbc);
        jdbc.update("INSERT INTO guest_visits SELECT (now() AT TIME ZONE 'Asia/Seoul')::date - ago, screen, channel, n FROM"
                + " (VALUES (0, 'MAP', 'NONE', 1), (6, 'MAP', 'INSTA', 2), (7, 'HOME', 'INSTA', 4), (90, 'HOME', 'INSTA', 8))"
                + " t (ago, screen, channel, n)");
        jdbc.update("INSERT INTO signup_counts SELECT date_trunc('week', now() AT TIME ZONE 'Asia/Seoul')::date - 7 * ago,"
                + " channel, n FROM (VALUES (0, 'THREADS', 1), (1, 'UNKNOWN', 2), (1, 'THREADS', 3), (2, 'INSTA', 9))"
                + " t (ago, channel, n)");

        mvc.perform(get("/api/admin/visits").with(TestUsers.login(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.guests", hasSize(Screen.values().length)))
                .andExpect(jsonPath("$.guests[0].screen").value("HOME"))
                .andExpect(jsonPath("$.guests[0].days7").value(0))
                .andExpect(jsonPath("$.guests[0].days90").value(4))
                .andExpect(jsonPath("$.guests[1].screen").value("MAP"))
                .andExpect(jsonPath("$.guests[1].days7").value(3))
                .andExpect(jsonPath("$.channels", hasSize(Channel.values().length + 1)))
                .andExpect(jsonPath("$.channels[0].channel").value("INSTA"))
                .andExpect(jsonPath("$.channels[0].days7").value(2))
                .andExpect(jsonPath("$.channels[0].days30").value(6))
                .andExpect(jsonPath("$.channels[1].channel").value("NONE"))
                // 이번 주의 것은 아직 보여주지 않는다
                .andExpect(jsonPath("$.signups", hasSize(3)))
                .andExpect(jsonPath("$.signups[0].channel").value("THREADS"))
                .andExpect(jsonPath("$.signups[0].signups").value(3))
                .andExpect(jsonPath("$.signups[1].channel").value("UNKNOWN"))
                .andExpect(jsonPath("$.signups[2].channel").value("INSTA"));
    }

    @Test
    void 가입한_사람만_동의하고_관리자만_본다() throws Exception {
        int notJoined = TestUsers.notJoined(jdbc);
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

    private ResultActions guest(String body) throws Exception {
        return mvc.perform(post("/api/visits").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private List<String> guests() {
        return jdbc.queryForList("SELECT screen || ' ' || channel || ' ' || visits FROM guest_visits"
                + " WHERE day = (now() AT TIME ZONE 'Asia/Seoul')::date ORDER BY 1", String.class);
    }

    private List<String> columns(String table) {
        return jdbc.queryForList("SELECT column_name FROM information_schema.columns WHERE table_name = ?",
                String.class, table);
    }

    private void assertConsent(int id, boolean expected) throws Exception {
        mvc.perform(get("/api/me").with(TestUsers.login(id))).andExpect(jsonPath("$.usageConsent").value(expected));
    }

    private int total() {
        return jdbc.queryForObject("SELECT COALESCE(sum(visits), 0) FROM screen_visits", Integer.class);
    }
}
