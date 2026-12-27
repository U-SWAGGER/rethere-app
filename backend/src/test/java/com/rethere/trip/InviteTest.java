package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.user.TestUsers;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 이름은 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class InviteTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int owner;
    int friend;
    int trip;

    @BeforeEach
    void 여행_하나() {
        owner = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = '주희' WHERE id = ?", owner);
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-30', 2)"
                + " RETURNING id", Integer.class);
        join(owner, "OWNER", "JOINED", true);
    }

    @Test
    void 만든_사람만_링크를_만든다() throws Exception {
        join(friend, "MEMBER", "JOINED", true);
        mvc.perform(post(url()).with(csrf())).andExpect(status().isUnauthorized());
        for (String body : List.of("{}", "{\"renew\":true}")) {
            create(friend, body).andExpect(status().isForbidden());
            create(TestUsers.member(jdbc), body).andExpect(status().isNotFound());
        }
        assertThat(jdbc.queryForObject("SELECT invite_key FROM trips WHERE id = ?", UUID.class, trip)).isNull();
        mvc.perform(post(url()).with(TestUsers.login(owner)).with(csrf())).andExpect(status().isOk());
    }

    @Test
    void 다시_열면_같은_링크이고_새로_만들면_이전_링크는_끝난다() throws Exception {
        String first = link("{}");
        assertThat(link("{}")).isEqualTo(first);
        assertThat(jdbc.queryForObject("SELECT invite_expires_at = now() + interval '7 days' FROM trips WHERE id = ?",
                Boolean.class, trip)).isTrue();

        String second = link("{\"renew\":true}");
        assertThat(second).isNotEqualTo(first);
        show(first).andExpect(status().isNotFound());
        accept(first, friend).andExpect(status().isNotFound());
        show(second).andExpect(status().isOk());
    }

    @Test
    void 일곱_날이_지나면_끝나고_다시_열면_새_링크다() throws Exception {
        String key = link("{}");
        jdbc.update("UPDATE trips SET invite_expires_at = now() WHERE id = ?", trip);
        show(key).andExpect(status().isNotFound());
        accept(key, friend).andExpect(status().isNotFound());
        assertThat(link("{}")).isNotEqualTo(key);
        assertThat(count("trip_members WHERE trip_id = " + trip)).isOne();
    }

    /** 새 칸이 생기면 여기서 걸린다. 누구나 보는 것이라 넣어도 되는지 먼저 정하고 고친다. */
    @Test
    void 수락하기_전에는_제목과_초대한_사람만_보인다() throws Exception {
        String key = link("{}");
        String body = show(key).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Map<String, Object> all = JsonPath.read(body, "$");
        assertThat(all).containsOnlyKeys("title", "inviterName", "expiresAt")
                .containsEntry("title", "지어낸 여행").containsEntry("inviterName", "주희");
        see(friend).andExpect(status().isNotFound());
    }

    @Test
    void 가입한_사람이_수락하면_일행이_되어_일정을_고친다() throws Exception {
        String key = link("{}");
        mvc.perform(post("/api/invites/" + key + "/accept").with(csrf())).andExpect(status().isUnauthorized());
        accept(key, TestUsers.notJoined(jdbc)).andExpect(status().isForbidden());

        accept(key, friend).andExpect(status().isOk()).andExpect(jsonPath("$.tripId").value(trip));

        see(friend).andExpect(status().isOk()).andExpect(jsonPath("$.owner").value(false));
        mvc.perform(post("/api/trips/" + trip + "/places").with(TestUsers.login(friend)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"점심\",\"kind\":\"MEAL\"}"))
                .andExpect(status().isCreated());
        // 일행은 다른 사람을 부를 수 없다
        create(friend, "{}").andExpect(status().isForbidden());
    }

    @Test
    void 두_번_수락해도_한_명이고_만든_사람에게_한_번만_알린다() throws Exception {
        String key = link("{}");
        long revision = revision();
        accept(key, friend).andExpect(status().isOk());
        accept(key, friend).andExpect(status().isOk()).andExpect(jsonPath("$.tripId").value(trip));
        accept(key, owner).andExpect(status().isOk());

        assertThat(count("trip_members WHERE trip_id = " + trip)).isEqualTo(2);
        assertThat(count("trip_members WHERE role = 'OWNER' AND user_id = " + owner)).isOne();
        // 정산 인원이 한 번 늘었다
        assertThat(revision()).isEqualTo(revision + 1);
        assertThat(jdbc.queryForMap("SELECT user_id, type, target_id, actor_id FROM notifications"))
                .isEqualTo(Map.of("user_id", owner, "type", "TRIP_JOINED", "target_id", trip, "actor_id", friend));
    }

    @Test
    void 초대만_받았거나_나갔던_사람은_있던_줄로_들어온다() throws Exception {
        int left = TestUsers.member(jdbc);
        int invitedRow = join(friend, "MEMBER", "INVITED", true);
        int leftRow = join(left, "MEMBER", "LEFT", false);
        String key = link("{}");
        accept(key, friend).andExpect(status().isOk());
        accept(key, left).andExpect(status().isOk());

        assertThat(jdbc.queryForList("SELECT id FROM trip_members WHERE trip_id = ? AND status = 'JOINED' AND role = 'MEMBER'"
                + " AND joined_at IS NOT NULL ORDER BY id", Integer.class, trip)).containsExactly(invitedRow, leftRow);
        // 참여한 일행은 모두 나누므로 정산에서 빠졌던 사람도 다시 들어간다
        assertThat(jdbc.queryForObject("SELECT in_settlement FROM trip_members WHERE id = ?", Boolean.class, leftRow)).isTrue();
    }

    @Test
    void 지운_여행과_없는_키와_다른_링크의_키는_열리지_않는다() throws Exception {
        String key = link("{}");
        String share = JsonPath.read(mvc.perform(post("/api/trips/" + trip + "/share").with(TestUsers.login(owner))
                .with(csrf())).andReturn().getResponse().getContentAsString(), "$.key");
        assertThat(share).isNotEqualTo(key);
        mvc.perform(get("/api/shared/" + key)).andExpect(status().isNotFound());
        for (String wrong : List.of(share, UUID.randomUUID().toString(), "abc", String.valueOf(trip))) {
            show(wrong).andExpect(status().isNotFound());
            accept(wrong, friend).andExpect(status().isNotFound());
        }

        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        show(key).andExpect(status().isNotFound());
        accept(key, friend).andExpect(status().isNotFound());
        create(owner, "{}").andExpect(status().isNotFound());
    }

    private String url() {
        return "/api/trips/" + trip + "/invites";
    }

    private ResultActions create(int user, String body) throws Exception {
        return mvc.perform(post(url()).with(TestUsers.login(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String link(String body) throws Exception {
        return JsonPath.read(create(owner, body).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(), "$.key");
    }

    private ResultActions show(String key) throws Exception {
        return mvc.perform(get("/api/invites/" + key));
    }

    private ResultActions accept(String key, int user) throws Exception {
        return mvc.perform(post("/api/invites/" + key + "/accept").with(TestUsers.login(user)).with(csrf()));
    }

    private ResultActions see(int user) throws Exception {
        return mvc.perform(get("/api/trips/" + trip).with(TestUsers.login(user)));
    }

    private long revision() {
        return jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Long.class, trip);
    }

    private int count(String from) {
        return jdbc.queryForObject("SELECT count(*) FROM " + from, Integer.class);
    }

    private int join(int user, String role, String status, boolean inSettlement) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, in_settlement, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, ?, CASE WHEN ? = 'JOINED' THEN now() END, gen_random_uuid()) RETURNING id",
                Integer.class, trip, user, role, status, inSettlement, status);
    }
}
