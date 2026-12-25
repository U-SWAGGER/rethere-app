package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.user.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
@Import(TripTest.OwnerProbe.class)
class TripTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int owner;
    int other;

    /** 만든 사람만 하는 API는 #24부터 있다. 규칙만 보려고 만든 시험용 API다 */
    @RestController
    static class OwnerProbe {
        private final TripAccess access;

        OwnerProbe(TripAccess access) {
            this.access = access;
        }

        @GetMapping("/api/probe/trips/{id}/owner")
        int owner(@PathVariable int id) {
            return access.requireOwner(id);
        }
    }

    @BeforeEach
    void 두_사람() {
        owner = TestUsers.member(jdbc);
        other = TestUsers.member(jdbc);
    }

    @Test
    void 여행을_만들면_만든_사람이_일행으로_들어간다() throws Exception {
        create("  지어낸 여행 ", "2027-01-30", "2027-02-02").andExpect(status().isCreated());

        int id = tripId();
        String trip = "{\"id\":%d,\"title\":\"지어낸 여행\",\"startDate\":\"2027-01-30\",\"endDate\":\"2027-02-02\"}"
                .formatted(id);
        as(owner, get("/api/trips/" + id)).andExpect(status().isOk()).andExpect(content().json(trip));
        as(owner, get("/api/trips")).andExpect(status().isOk()).andExpect(content().json("[" + trip + "]"));
        assertThat(jdbc.queryForMap("SELECT * FROM trip_members"))
                .containsEntry("trip_id", id).containsEntry("user_id", owner).containsEntry("role", "OWNER")
                .containsEntry("status", "JOINED").containsEntry("in_settlement", true)
                .doesNotContainEntry("record_key", null).doesNotContainEntry("joined_at", null);
    }

    @Test
    void 오는_날을_비우면_하루_여행이다() throws Exception {
        create("하루", "2027-01-14", null).andExpect(status().isCreated())
                .andExpect(content().json("{\"startDate\":\"2027-01-14\",\"endDate\":\"2027-01-14\"}"));
    }

    @Test
    void 잘못된_날짜로는_만들_수_없다() throws Exception {
        create("여행", null, null).andExpect(status().isBadRequest());
        create("여행", null, "2027-01-14").andExpect(status().isBadRequest());
        create("여행", "2027-01-14", "2027-01-13").andExpect(status().isBadRequest());
        create("여행", "2027-02-30", null).andExpect(status().isBadRequest());
        create("여행", "+999999-01-01", null).andExpect(status().isBadRequest());
        create("여행", "2027-01-01", "2027-02-01").andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM trips", Integer.class)).isZero();

        create("여행", "2027-01-01", "2027-01-31").andExpect(status().isCreated());
    }

    @Test
    void 이름은_1자부터_20자까지다() throws Exception {
        create(null, "2027-01-14", null).andExpect(status().isBadRequest());
        create("  ", "2027-01-14", null).andExpect(status().isBadRequest());
        create("가\\n나", "2027-01-14", null).andExpect(status().isBadRequest());
        create("가".repeat(21), "2027-01-14", null).andExpect(status().isBadRequest());
        create("가".repeat(20), "2027-01-14", null).andExpect(status().isCreated());
    }

    @Test
    void 일행이_아니면_친구여도_관리자여도_볼_수_없다() throws Exception {
        int id = createTrip();
        jdbc.update("INSERT INTO friendships (requester_id, receiver_id, requested_at, accepted_at)"
                + " VALUES (?, ?, now(), now())", owner, other);

        cannotSee(other, id);
        cannotSee(TestUsers.admin(jdbc), id);
        as(TestUsers.notJoined(jdbc), get("/api/trips/" + id)).andExpect(status().isForbidden());
        mvc.perform(get("/api/trips/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/trips")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"INVITED", "LEFT"})
    void 참여하지_않은_일행은_볼_수_없다(String status) throws Exception {
        int id = createTrip();
        addMember(id, other, status);

        cannotSee(other, id);
    }

    @Test
    void 지운_여행은_만든_사람도_볼_수_없다() throws Exception {
        int id = createTrip();
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", id);

        cannotSee(owner, id);
    }

    @Test
    void 참여한_일행은_보지만_만든_사람은_아니다() throws Exception {
        int id = createTrip();
        addMember(id, other, "JOINED");

        as(other, get("/api/trips/" + id)).andExpect(status().isOk());
        assertThat(list(other)).contains("\"id\":" + id);
        as(other, get("/api/probe/trips/" + id + "/owner")).andExpect(status().isForbidden());
        // 사용자 번호가 아니라 일행 번호를 준다
        as(owner, get("/api/probe/trips/" + id + "/owner")).andExpect(status().isOk()).andExpect(content().string(
                jdbc.queryForObject("SELECT id::text FROM trip_members WHERE user_id = ?", String.class, owner)));
    }

    private void cannotSee(int user, int id) throws Exception {
        as(user, get("/api/trips/" + id)).andExpect(status().isNotFound());
        as(user, get("/api/probe/trips/" + id + "/owner")).andExpect(status().isNotFound());
        assertThat(list(user)).isEqualTo("[]");
    }

    private int createTrip() throws Exception {
        create("지어낸 여행", "2027-01-14", null).andExpect(status().isCreated());
        return tripId();
    }

    private int tripId() {
        return jdbc.queryForObject("SELECT id FROM trips", Integer.class);
    }

    private void addMember(int trip, int user, String status) {
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, now(), gen_random_uuid())", trip, user, status);
    }

    private String list(int user) throws Exception {
        return as(user, get("/api/trips")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private ResultActions create(String title, String start, String end) throws Exception {
        return as(owner, post("/api/trips").contentType(MediaType.APPLICATION_JSON).content(
                "{\"title\":%s,\"startDate\":%s,\"endDate\":%s}".formatted(json(title), json(start), json(end))));
    }

    private static String json(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private ResultActions as(int user, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()));
    }
}
