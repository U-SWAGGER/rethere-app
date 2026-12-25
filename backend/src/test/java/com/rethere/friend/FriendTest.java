package com.rethere.friend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.user.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class FriendTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int me;
    int other;
    int stranger;

    @BeforeEach
    void 세_사람() {
        me = TestUsers.member(jdbc);
        other = TestUsers.member(jdbc);
        stranger = TestUsers.member(jdbc);
    }

    @Test
    void 상대가_수락해야_친구가_된다() throws Exception {
        request(me, code(other)).andExpect(status().isNoContent());
        assertThat(list(me)).contains("\"SENT\"").doesNotContain("\"FRIEND\"").doesNotContain(code(other));
        assertThat(list(other)).contains("\"RECEIVED\"").doesNotContain("\"FRIEND\"").doesNotContain(code(me));
        assertThat(jdbc.queryForMap("SELECT type, target_id, actor_id FROM notifications WHERE user_id = ?", other))
                .containsEntry("type", "FRIEND_REQUEST").containsEntry("target_id", me).containsEntry("actor_id", me);

        // 요청한 사람이나 남이 대신 수락할 수 없다
        as(me, post("/api/friends/" + row() + "/accept")).andExpect(status().isNotFound());
        as(stranger, post("/api/friends/" + row() + "/accept")).andExpect(status().isNotFound());
        assertThat(list(me)).doesNotContain("\"FRIEND\"");

        as(other, post("/api/friends/" + row() + "/accept")).andExpect(status().isNoContent());
        assertThat(list(me)).contains("\"FRIEND\"");
        assertThat(list(other)).contains("\"FRIEND\"");
        assertThat(list(stranger)).contains("\"list\":[]");
    }

    @Test
    void 서로_요청해도_한_줄이고_알림도_한_번이다() throws Exception {
        request(me, code(other)).andExpect(status().isNoContent());
        request(me, code(other)).andExpect(status().isConflict());
        request(other, code(me)).andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM friendships", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class)).isEqualTo(1);
    }

    @Test
    void 나와_없는_코드에는_요청할_수_없다() throws Exception {
        request(me, code(me)).andExpect(status().isBadRequest());
        request(me, code(me).toLowerCase()).andExpect(status().isBadRequest());
        request(me, " ").andExpect(status().isBadRequest());
        as(me, post("/api/friends").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        request(me, "없는코드").andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM friendships", Integer.class)).isZero();
    }

    @Test
    void 두_사람만_지울_수_있고_지우면_다시_요청할_수_있다() throws Exception {
        request(me, " " + code(other).toLowerCase() + " ").andExpect(status().isNoContent());
        as(stranger, delete("/api/friends/" + row())).andExpect(status().isNotFound());
        as(other, delete("/api/friends/" + row())).andExpect(status().isNoContent());
        assertThat(list(me)).contains("\"list\":[]");

        request(other, code(me)).andExpect(status().isNoContent());
        as(me, post("/api/friends/" + row() + "/accept")).andExpect(status().isNoContent());
        as(other, delete("/api/friends/" + row())).andExpect(status().isNoContent());
        assertThat(list(me)).contains("\"list\":[]");
    }

    @Test
    void 가입을_끝내지_않으면_쓸_수_없다() throws Exception {
        as(TestUsers.notJoined(jdbc), get("/api/friends")).andExpect(status().isForbidden());
        mvc.perform(get("/api/friends")).andExpect(status().isUnauthorized());
    }

    private ResultActions request(int user, String code) throws Exception {
        return as(user, post("/api/friends").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"%s\"}".formatted(code)));
    }

    private String list(int user) throws Exception {
        return as(user, get("/api/friends")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private ResultActions as(int user, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()));
    }

    private String code(int user) {
        return jdbc.queryForObject("SELECT friend_code FROM users WHERE id = ?", String.class, user);
    }

    private int row() {
        return jdbc.queryForObject("SELECT id FROM friendships", Integer.class);
    }
}
