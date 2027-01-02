package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.SharedDb;
import com.rethere.user.TestUsers;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** 보기 링크에서 편집 요청하기(#225). 이름은 지어낸 것이다. */
@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class EditRequestTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int owner;
    int guest;
    int trip;
    String key;

    @BeforeEach
    void 보기_링크를_보낸_여행() {
        owner = TestUsers.member(jdbc);
        guest = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = '만든이닉네임' WHERE id = ?", owner);
        jdbc.update("UPDATE users SET nickname = '지은', tag = 'P4R7TW' WHERE id = ?", guest);
        trip = trip(owner);
        key = jdbc.queryForObject("SELECT share_key::text FROM trips WHERE id = ?", String.class, trip);
    }

    @Test
    void 승인하면_일행이_되어_함께_고치고_요청한_사람에게_알린다() throws Exception {
        mine(guest).andExpect(jsonPath("$.state").value("NONE")).andExpect(jsonPath("$.canAsk").value(true));
        long revision = revision();
        ask(guest).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("PENDING"))
                .andExpect(jsonPath("$.canAsk").value(false));
        assertThat(notified()).containsExactly(
                Map.of("user_id", owner, "type", "EDIT_REQUESTED", "target_id", trip, "actor_id", guest));
        list(owner).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].nickname").value("지은"))
                .andExpect(jsonPath("$[0].tag").value("P4R7TW")).andExpect(jsonPath("$[0].length()").value(4));
        // 승인하기 전에는 보기만 한다
        for (String path : List.of("", "/members", "/memos", "/expenses", "/settlement", "/changes", "/edit-requests")) {
            as(guest, get("/api/trips/" + trip + path)).andExpect(status().isNotFound());
        }
        assertThat(revision()).isEqualTo(revision);

        approve(owner, id()).andExpect(status().isNoContent());
        as(guest, get("/api/trips/" + trip)).andExpect(status().isOk()).andExpect(jsonPath("$.owner").value(false));
        mine(guest).andExpect(jsonPath("$.state").value("JOINED")).andExpect(jsonPath("$.tripId").value(trip));
        list(owner).andExpect(jsonPath("$.length()").value(0));
        assertThat(revision()).isEqualTo(revision + 1);
        assertThat(notified()).hasSize(2)
                .contains(Map.of("user_id", guest, "type", "EDIT_APPROVED", "target_id", trip, "actor_id", owner));
        // 두 알림 모두 받은 사람의 알림함에 보인다
        jdbc.update("UPDATE notifications SET send_at = now()");
        for (int user : List.of(owner, guest)) {
            as(user, get("/api/notifications")).andExpect(jsonPath("$[0].title").value("지어낸 여행"));
        }
    }

    @Test
    void 두_번_요청하거나_두_번_승인해도_한_번만_알리고_한_명만_늘어난다() throws Exception {
        ask(guest).andExpect(status().isOk());
        ask(guest).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("PENDING"));
        assertThat(notified()).hasSize(1);
        int id = id();
        approve(owner, id).andExpect(status().isNoContent());
        approve(owner, id).andExpect(status().isNoContent());
        reject(owner, id).andExpect(status().isConflict());
        ask(guest).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("JOINED"));
        assertThat(count("trip_members WHERE trip_id = " + trip)).isEqualTo(2);
        assertThat(notified()).hasSize(2);
    }

    @Test
    void 만든_사람만_보고_승인하고_거절한다() throws Exception {
        ask(guest);
        int id = id();
        int member = TestUsers.member(jdbc);
        join(trip, member, "MEMBER");
        for (int user : List.of(member, guest, TestUsers.member(jdbc))) {
            int expected = user == member ? 403 : 404;
            list(user).andExpect(status().is(expected));
            approve(user, id).andExpect(status().is(expected));
            reject(user, id).andExpect(status().is(expected));
        }
        mvc.perform(post(requests() + "/" + id + "/approve").with(csrf())).andExpect(status().isUnauthorized());

        // 다른 여행을 만든 사람은 남의 요청을 자기 여행의 주소로 승인할 수 없다
        int other = TestUsers.member(jdbc);
        int otherTrip = trip(other);
        for (String action : List.of("approve", "reject")) {
            as(other, post("/api/trips/" + otherTrip + "/edit-requests/" + id + "/" + action)).andExpect(status().isNotFound());
        }
        assertThat(jdbc.queryForObject("SELECT status FROM trip_edit_requests", String.class)).isEqualTo("PENDING");
        assertThat(count("trip_members WHERE user_id = " + guest)).isZero();
    }

    @Test
    void 거절은_알리지_않고_세_번까지_다시_요청한다() throws Exception {
        ask(guest).andExpect(status().isOk());
        for (int retry = 1; retry <= 3; retry++) {
            reject(owner, id()).andExpect(status().isNoContent());
            reject(owner, id()).andExpect(status().isNoContent());
            mine(guest).andExpect(jsonPath("$.state").value("REJECTED")).andExpect(jsonPath("$.canAsk").value(true));
            ask(guest).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("PENDING"));
            later();
        }
        reject(owner, id());
        mine(guest).andExpect(jsonPath("$.state").value("REJECTED")).andExpect(jsonPath("$.canAsk").value(false));
        ask(guest).andExpect(status().isTooManyRequests());
        approve(owner, id()).andExpect(status().isConflict());
        list(owner).andExpect(jsonPath("$.length()").value(0));
        assertThat(count("notifications WHERE user_id = " + guest)).isZero();
        assertThat(count("notifications WHERE user_id = " + owner)).isEqualTo(4);
    }

    @Test
    void 내보낸_사람도_세_번까지_요청하고_승인하면_횟수가_0이_된다() throws Exception {
        ask(guest);
        approve(owner, id());
        kick();
        mine(guest).andExpect(jsonPath("$.state").value("NONE")).andExpect(jsonPath("$.canAsk").value(true))
                .andExpect(jsonPath("$.tripId").doesNotExist());
        for (int retry = 1; retry <= 2; retry++) {
            later();
            ask(guest).andExpect(status().isOk());
            assertThat(retries()).isEqualTo(retry);
            reject(owner, id());
        }
        later();
        ask(guest).andExpect(status().isOk());
        assertThat(retries()).isEqualTo(3);
        approve(owner, id()).andExpect(status().isNoContent());
        assertThat(retries()).isZero();

        kick();
        for (int retry = 1; retry <= 3; retry++) {
            later();
            ask(guest).andExpect(status().isOk());
            reject(owner, id());
        }
        ask(guest).andExpect(status().isTooManyRequests());
    }

    /** 보기 링크를 가진 사람이 보는 것이다. 새 칸이 생기면 여기서 걸린다. */
    @Test
    void 승인되지_않은_사람에게_만든_사람과_여행_번호를_주지_않는다() throws Exception {
        for (ResultActions answer : List.of(mine(guest), ask(guest), mine(guest))) {
            String body = answer.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(JsonPath.<Map<String, Object>>read(body, "$")).containsOnlyKeys("state", "canAsk");
            assertThat(body).doesNotContain("만든이닉네임", String.valueOf(trip));
        }
    }

    @Test
    void 로그인하고_가입한_사람만_열린_링크로_요청한다() throws Exception {
        mvc.perform(get(shared(key))).andExpect(status().isUnauthorized());
        mvc.perform(post(shared(key)).with(csrf())).andExpect(status().isUnauthorized());
        ask(TestUsers.notJoined(jdbc)).andExpect(status().isForbidden());
        for (String wrong : List.of(UUID.randomUUID().toString(), "abc", String.valueOf(trip))) {
            as(guest, get(shared(wrong))).andExpect(status().isNotFound());
            as(guest, post(shared(wrong))).andExpect(status().isNotFound());
        }
        mine(owner).andExpect(jsonPath("$.state").value("JOINED"));

        ask(guest);
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        ask(guest).andExpect(status().isNotFound());
        approve(owner, id()).andExpect(status().isNotFound());
    }

    @Test
    void 기다리는_동안_초대를_수락하면_요청도_끝난다() throws Exception {
        ask(guest);
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, status, record_key, invited_until)"
                + " VALUES (?, ?, 'INVITED', gen_random_uuid(), now() + interval '7 days')", trip, guest);
        as(guest, post("/api/trips/" + trip + "/invites/me/accept")).andExpect(status().isOk());
        list(owner).andExpect(jsonPath("$.length()").value(0));
        approve(owner, id()).andExpect(status().isNoContent());
        assertThat(count("trip_members WHERE trip_id = " + trip)).isEqualTo(2);
        assertThat(count("notifications WHERE type = 'EDIT_APPROVED'")).isZero();
    }

    private String shared(String key) {
        return "/api/shared/" + key + "/edit-request";
    }

    private String requests() {
        return "/api/trips/" + trip + "/edit-requests";
    }

    private ResultActions as(int user, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()));
    }

    private ResultActions mine(int user) throws Exception {
        return as(user, get(shared(key)));
    }

    private ResultActions ask(int user) throws Exception {
        return as(user, post(shared(key)));
    }

    private ResultActions list(int user) throws Exception {
        return as(user, get(requests()));
    }

    private ResultActions approve(int user, int id) throws Exception {
        return as(user, post(requests() + "/" + id + "/approve"));
    }

    private ResultActions reject(int user, int id) throws Exception {
        return as(user, post(requests() + "/" + id + "/reject"));
    }

    private void kick() throws Exception {
        int row = jdbc.queryForObject("SELECT id FROM trip_members WHERE trip_id = ? AND user_id = ?", Integer.class, trip, guest);
        as(owner, delete("/api/trips/" + trip + "/members/" + row)).andExpect(status().isNoContent());
    }

    /** 같은 시각의 같은 알림은 한 번만 들어간다. 앞의 것을 하루 전으로 옮긴다. */
    private void later() {
        jdbc.update("UPDATE notifications SET send_at = send_at - interval '1 day'");
    }

    private int id() {
        return jdbc.queryForObject("SELECT id FROM trip_edit_requests WHERE trip_id = ?", Integer.class, trip);
    }

    private int retries() {
        return jdbc.queryForObject("SELECT retries FROM trip_edit_requests WHERE trip_id = ?", Integer.class, trip);
    }

    private long revision() {
        return jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Long.class, trip);
    }

    private List<Map<String, Object>> notified() {
        return jdbc.queryForList("SELECT user_id, type, target_id, actor_id FROM notifications ORDER BY id");
    }

    private int count(String from) {
        return jdbc.queryForObject("SELECT count(*) FROM " + from, Integer.class);
    }

    private int trip(int user) {
        int id = jdbc.queryForObject("INSERT INTO trips (title, start_date, days, share_key)"
                + " VALUES ('지어낸 여행', '2027-01-30', 2, gen_random_uuid()) RETURNING id", Integer.class);
        join(id, user, "OWNER");
        return id;
    }

    private void join(int trip, int user, String role) {
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, 'JOINED', now(), gen_random_uuid())", trip, user, role);
    }
}
