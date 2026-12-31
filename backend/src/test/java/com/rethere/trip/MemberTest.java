package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.SharedDb;
import com.rethere.user.TestUsers;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 이름은 지어낸 것이다. */
@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class MemberTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int owner;
    int friend;
    int trip;
    /** owner의 일행 번호. */
    int me;

    @BeforeEach
    void 여행_하나() {
        owner = user("주희");
        friend = user("현우");
        trip = newTrip();
        me = add(trip, owner, null, "OWNER", "JOINED", true);
    }

    @Test
    void 상태마다_이름과_태그와_정산에_들어가는지가_나온다() throws Exception {
        int joined = add(trip, friend, null, "MEMBER", "JOINED", true);
        int excluded = add(trip, user("민지"), null, "MEMBER", "JOINED", false);
        int invited = add(trip, user("수빈"), null, "MEMBER", "INVITED", true);
        int left = add(trip, user("지호"), null, "MEMBER", "LEFT", true);
        int nameOnly = add(trip, null, "이름만", "MEMBER", "NAME_ONLY", true);
        int withdrawn = add(trip, null, null, "MEMBER", "LEFT", true);
        // 다른 여행의 일행은 나오지 않는다
        add(newTrip(), user("남의 일행"), null, "OWNER", "JOINED", true);

        // 순서까지 본다. 사용자 번호처럼 적지 않은 값이 나와도 실패한다
        list(friend).andExpect(status().isOk()).andExpect(content().json("""
                [{"id":%d,"name":"주희","tag":"%s","status":"JOINED","inSettlement":true,"owner":true,"me":false},
                 {"id":%d,"name":"현우","tag":"%s","status":"JOINED","inSettlement":true,"owner":false,"me":true},
                 {"id":%d,"name":"민지","tag":"%s","status":"JOINED","inSettlement":false,"owner":false,"me":false},
                 {"id":%d,"name":"수빈","tag":"%s","status":"INVITED","inSettlement":false,"owner":false,"me":false},
                 {"id":%d,"name":"지호","tag":"%s","status":"LEFT","inSettlement":true,"owner":false,"me":false},
                 {"id":%d,"name":"이름만","status":"NAME_ONLY","inSettlement":true,"owner":false,"me":false},
                 {"id":%d,"name":"탈퇴한 일행","status":"LEFT","inSettlement":true,"owner":false,"me":false}]"""
                .formatted(me, tag(me), joined, tag(joined), excluded, tag(excluded), invited, tag(invited), left, tag(left),
                        nameOnly, withdrawn), JsonCompareMode.STRICT));
    }

    /** 조건과 이름이 정산과 이 API에 따로 있다. 하나만 고치면 여기서 걸린다. */
    @Test
    void 정산에_들어가는_사람이_정산_API와_같다() throws Exception {
        for (String status : List.of("JOINED", "INVITED", "LEFT")) {
            add(trip, user(status), null, "MEMBER", status, true);
            add(trip, user(status + " 뺌"), null, "MEMBER", status, false);
        }
        add(trip, null, "이름만", "MEMBER", "NAME_ONLY", true);
        add(trip, null, "이름만 뺌", "MEMBER", "NAME_ONLY", false);
        add(trip, null, null, "MEMBER", "LEFT", true);

        String members = list(owner).andReturn().getResponse().getContentAsString();
        String settlement = mvc.perform(get("/api/trips/" + trip + "/settlement").with(TestUsers.login(owner)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        for (String field : List.of("id", "name", "status")) {
            List<Object> here = JsonPath.read(members, "$[?(@.inSettlement == true)]." + field);
            List<Object> there = JsonPath.read(settlement, "$.members[*]." + field);
            assertThat(here).hasSize(5).isEqualTo(there);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"INVITED", "LEFT"})
    void 참여하지_않은_일행은_볼_수_없다(String status) throws Exception {
        add(trip, friend, null, "MEMBER", status, true);

        list(friend).andExpect(status().isNotFound());
    }

    @Test
    void 일행이_아니면_친구여도_관리자여도_볼_수_없다() throws Exception {
        jdbc.update("INSERT INTO friendships (requester_id, receiver_id, requested_at, accepted_at)"
                + " VALUES (?, ?, now(), now())", owner, friend);

        list(friend).andExpect(status().isNotFound());
        list(TestUsers.admin(jdbc)).andExpect(status().isNotFound());
        list(TestUsers.notJoined(jdbc)).andExpect(status().isForbidden());
        mvc.perform(get(url())).andExpect(status().isUnauthorized());
    }

    @Test
    void 지운_여행은_만든_사람도_볼_수_없다() throws Exception {
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);

        list(owner).andExpect(status().isNotFound());
    }

    private String url() {
        return "/api/trips/" + trip + "/members";
    }

    private ResultActions list(int user) throws Exception {
        return mvc.perform(get(url()).with(TestUsers.login(user)));
    }

    private String tag(int member) {
        return jdbc.queryForObject("SELECT u.tag FROM trip_members m JOIN users u ON u.id = m.user_id WHERE m.id = ?",
                String.class, member);
    }

    private int user(String nickname) {
        int id = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = ? WHERE id = ?", nickname, id);
        return id;
    }

    private int newTrip() {
        return jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-14', 1)"
                + " RETURNING id", Integer.class);
    }

    private int add(int trip, Integer user, String name, String role, String status, boolean inSettlement) {
        return jdbc.queryForObject("""
                INSERT INTO trip_members (trip_id, user_id, name, role, status, in_settlement, joined_at, record_key)
                VALUES (?, ?::int, ?, ?, ?, ?, CASE WHEN ? = 'JOINED' THEN now() END,
                        CASE WHEN ?::int IS NOT NULL THEN gen_random_uuid() END) RETURNING id
                """, Integer.class, trip, user, name, role, status, inSettlement, status, user);
    }
}
