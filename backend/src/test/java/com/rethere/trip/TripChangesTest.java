package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.SharedDb;
import com.rethere.user.TestUsers;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;

/** 적은 글과 이름은 모두 지어낸 것이다. */
@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class TripChangesTest {

    private static final String MEAL = "{\"name\":\"지어낸 식당\",\"kind\":\"MEAL\"}";
    private static final String MEMO = "{\"content\":\"우산 챙기기\"}";
    private static final String LUNCH = "{\"name\":\"점심\",\"amount\":12000}";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int owner;
    int friend;
    int trip;
    int friendMember;

    @BeforeEach
    void 둘이_가는_여행() {
        owner = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = '민지' WHERE id = ?", owner);
        jdbc.update("UPDATE users SET nickname = '현우' WHERE id = ?", friend);
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-14', 2)"
                + " RETURNING id", Integer.class);
        join(owner, "OWNER", "JOINED");
        friendMember = join(friend, "MEMBER", "JOINED");
    }

    @Test
    void 일정과_메모와_지출을_더하고_고치고_지우면_한_줄씩_남는다() throws Exception {
        int place = add(owner, "/places", MEAL);
        send(owner, HttpMethod.PATCH, "/places/" + place, "{\"memo\":\"예약함\"}").andExpect(status().isOk());
        send(owner, HttpMethod.DELETE, "/places/" + place, "").andExpect(status().isNoContent());
        int memo = add(friend, "/memos", MEMO);
        send(friend, HttpMethod.PATCH, "/memos/" + memo, "{\"checked\":true}").andExpect(status().isOk());
        send(friend, HttpMethod.DELETE, "/memos/" + memo, "").andExpect(status().isNoContent());
        int expense = add(owner, "/expenses", LUNCH);
        send(owner, HttpMethod.PATCH, "/expenses/" + expense, "{\"amount\":13000}").andExpect(status().isOk());
        send(owner, HttpMethod.DELETE, "/expenses/" + expense, "").andExpect(status().isNoContent());

        // 나중에 한 것부터다
        assertThat(lines(friend)).containsExactly("민지 EXPENSE REMOVED", "민지 EXPENSE EDITED", "민지 EXPENSE ADDED",
                "현우 MEMO REMOVED", "현우 MEMO EDITED", "현우 MEMO ADDED",
                "민지 PLAN REMOVED", "민지 PLAN EDITED", "민지 PLAN ADDED");
    }

    @Test
    void 여행의_이름과_날짜를_고쳐도_일정을_고친_것이다() throws Exception {
        mvc.perform(MockMvcRequestBuilders.patch("/api/trips/" + trip).with(TestUsers.login(friend)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"새 이름\",\"startDate\":\"2027-01-15\"}")).andExpect(status().isOk());

        assertThat(lines(owner)).containsExactly("현우 PLAN EDITED");
    }

    @Test
    void 바뀐_내용은_저장하지도_보내지도_않는다() throws Exception {
        add(owner, "/memos", MEMO);

        Map<String, Object> line = JsonPath.read(changes(owner).andReturn().getResponse().getContentAsString(), "$[0]");
        assertThat(line).containsOnlyKeys("id", "name", "area", "action", "at");
        assertThat(jdbc.queryForMap("SELECT * FROM trip_changes WHERE trip_id = ?", trip))
                .containsOnlyKeys("id", "trip_id", "member_id", "area", "action", "changed_at");
    }

    @Test
    void 같은_사람이_같은_일을_10분_안에_또_하면_한_줄로_합치고_맨_앞에_온다() throws Exception {
        add(owner, "/memos", MEMO);
        add(friend, "/memos", MEMO);
        add(owner, "/expenses", LUNCH);
        age("9 minutes");

        add(owner, "/memos", MEMO);

        assertThat(lines(owner)).containsExactly("민지 MEMO ADDED", "민지 EXPENSE ADDED", "현우 MEMO ADDED");
    }

    @Test
    void 십_분이_지났으면_새_줄이다() throws Exception {
        add(owner, "/memos", MEMO);
        age("11 minutes");

        add(owner, "/memos", MEMO);

        assertThat(lines(owner)).containsExactly("민지 MEMO ADDED", "민지 MEMO ADDED");
    }

    @Test
    void 저장하지_못한_일은_남지_않는다() throws Exception {
        send(owner, HttpMethod.POST, "/places", "{}").andExpect(status().isBadRequest());
        send(owner, HttpMethod.PATCH, "/places/1", "{\"memo\":\"글\"}").andExpect(status().isNotFound());
        send(owner, HttpMethod.DELETE, "/places/1", "").andExpect(status().isNotFound());
        send(owner, HttpMethod.POST, "/memos", "{\"content\":\" \"}").andExpect(status().isBadRequest());
        send(owner, HttpMethod.PATCH, "/memos/1", "{\"checked\":true}").andExpect(status().isNotFound());
        send(owner, HttpMethod.DELETE, "/memos/1", "").andExpect(status().isNotFound());
        send(owner, HttpMethod.POST, "/expenses", "{\"name\":\"점심\",\"amount\":0}").andExpect(status().isBadRequest());
        send(owner, HttpMethod.PATCH, "/expenses/1", "{\"amount\":1}").andExpect(status().isNotFound());
        send(owner, HttpMethod.DELETE, "/expenses/1", "").andExpect(status().isNotFound());
        send(TestUsers.member(jdbc), HttpMethod.POST, "/memos", MEMO).andExpect(status().isNotFound());

        assertThat(lines(owner)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"INVITED", "LEFT"})
    void 참여하지_않은_일행은_볼_수_없다(String status) throws Exception {
        int other = TestUsers.member(jdbc);
        join(other, "MEMBER", status);

        changes(other).andExpect(status().isNotFound());
    }

    @Test
    void 일행이_아니면_보기_링크를_받았거나_관리자여도_볼_수_없다() throws Exception {
        add(owner, "/memos", MEMO);
        String key = JsonPath.read(send(owner, HttpMethod.POST, "/share", "").andReturn().getResponse()
                .getContentAsString(), "$.key");

        changes(TestUsers.member(jdbc)).andExpect(status().isNotFound());
        changes(TestUsers.admin(jdbc)).andExpect(status().isNotFound());
        mvc.perform(get("/api/trips/" + trip + "/changes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/shared/" + key)).andExpect(status().isOk()).andExpect(jsonPath("$.changes").doesNotExist());
        mvc.perform(get("/api/shared/" + key + "/changes")).andExpect(status().is4xxClientError());
    }

    @Test
    void 탈퇴한_일행의_줄은_이름_없이_남는다() throws Exception {
        add(friend, "/memos", MEMO);
        jdbc.update("UPDATE trip_members SET status = 'LEFT', user_id = NULL, record_key = NULL WHERE id = ?",
                friendMember);

        assertThat(lines(owner)).containsExactly("null MEMO ADDED");
    }

    @Test
    void 서른_줄까지_보내고_다른_여행의_것은_섞이지_않는다() throws Exception {
        for (int i = 0; i < 31; i++) {
            add(owner, "/memos", MEMO);
            age("11 minutes");
        }
        changes(owner).andExpect(jsonPath("$", hasSize(TripChanges.SHOWN)));

        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('다른 여행', '2027-01-14', 1)"
                + " RETURNING id", Integer.class);
        join(owner, "OWNER", "JOINED");
        assertThat(lines(owner)).isEmpty();
    }

    @Test
    void 여행을_완전히_지우면_로그도_지워진다() throws Exception {
        add(owner, "/memos", MEMO);

        assertThat(jdbc.update("DELETE FROM trips WHERE id = ?", trip)).isOne();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM trip_changes WHERE trip_id = ?", Integer.class, trip))
                .isZero();
    }

    /** 이 여행의 로그가 모두 그만큼 전의 일이 된다. */
    private void age(String interval) {
        jdbc.update("UPDATE trip_changes SET changed_at = changed_at - ?::interval WHERE trip_id = ?", interval, trip);
    }

    private List<String> lines(int user) throws Exception {
        List<Map<String, Object>> list = JsonPath.read(changes(user).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8), "$");
        return list.stream().map(c -> c.get("name") + " " + c.get("area") + " " + c.get("action")).toList();
    }

    private ResultActions changes(int user) throws Exception {
        return mvc.perform(get("/api/trips/" + trip + "/changes").with(TestUsers.login(user)));
    }

    private int add(int user, String path, String body) throws Exception {
        return JsonPath.read(send(user, HttpMethod.POST, path, body).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString(), "$.id");
    }

    private ResultActions send(int user, HttpMethod method, String path, String body) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/trips/" + trip + path)
                .contentType(MediaType.APPLICATION_JSON).content(body).with(TestUsers.login(user)).with(csrf()));
    }

    private int join(int user, String role, String status) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, now(), gen_random_uuid()) RETURNING id", Integer.class, trip, user, role,
                status);
    }
}
