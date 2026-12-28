package com.rethere.notification;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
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

/** 여행과 작품은 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class NotificationInboxTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int me;
    int friend;
    int trip;

    @BeforeEach
    void 두_사람과_여행() {
        me = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-14', 1)"
                + " RETURNING id", Integer.class);
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, status, joined_at, record_key)"
                + " VALUES (?, ?, 'JOINED', now(), gen_random_uuid())", trip, me);
    }

    @Test
    void 최근_것부터_이름과_함께_주고_아직_보낼_때가_아닌_것은_없다() throws Exception {
        befriend();
        int work = TestPlaces.work(jdbc, "지어낸 작품", null);
        int request = insert("FRIEND_REQUEST", friend, friend, 3);
        int anniversary = insert("ANNIVERSARY", work, null, 2);
        int joined = insert("TRIP_JOINED", trip, friend, 1);
        insert("REVIEW_REQUEST", trip, null, -60);

        list().andExpect(jsonPath("$[*].id", contains(joined, anniversary, request)))
                .andExpect(jsonPath("$[0].type").value("TRIP_JOINED")).andExpect(jsonPath("$[0].targetId").value(trip))
                .andExpect(jsonPath("$[0].title").value("지어낸 여행"))
                .andExpect(jsonPath("$[0].actorName").value("지어낸 회원")).andExpect(jsonPath("$[0].read").value(false))
                .andExpect(jsonPath("$[1].title").value("지어낸 작품")).andExpect(jsonPath("$[1].actorName").value(nullValue()))
                .andExpect(jsonPath("$[2].title").value(nullValue()));
    }

    @Test
    void 지운_여행과_취소한_친구_요청의_알림은_나오지_않는다() throws Exception {
        befriend();
        insert("FRIEND_REQUEST", friend, friend, 1);
        insert("TRIP_JOINED", trip, friend, 1);
        insert("ANNIVERSARY", -1, null, 1);
        list().andExpect(jsonPath("$", hasSize(2)));

        jdbc.update("DELETE FROM friendships WHERE receiver_id = ?", me);
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        list().andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void 초대_알림은_초대받은_동안만_보이고_나가면_여행_이름을_알_수_없다() throws Exception {
        insert("TRIP_INVITE", trip, friend, 1);
        insert("REVIEW_REQUEST", trip, null, 1);
        jdbc.update("UPDATE trip_members SET status = 'INVITED', joined_at = NULL,"
                + " invited_until = now() + interval '1 day' WHERE user_id = ?", me);
        list().andExpect(jsonPath("$[*].type", contains("TRIP_INVITE")));

        // 기간이 지나도 status는 INVITED로 남는다
        jdbc.update("UPDATE trip_members SET invited_until = now() WHERE user_id = ?", me);
        list().andExpect(jsonPath("$", hasSize(0)));

        jdbc.update("UPDATE trip_members SET status = 'LEFT' WHERE user_id = ?", me);
        list().andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void 보낸_번호만_읽음이_된다() throws Exception {
        int seen = insert("TRIP_JOINED", trip, friend, 2);
        int fresh = insert("REVIEW_REQUEST", trip, null, 1);

        read(me, "{\"ids\":[%d]}".formatted(seen)).andExpect(status().isNoContent());
        list().andExpect(jsonPath("$[*].id", contains(fresh, seen))).andExpect(jsonPath("$[*].read", contains(false, true)));
    }

    @Test
    void 다른_사람의_알림은_볼_수도_읽음으로_바꿀_수도_없다() throws Exception {
        int mine = insert("TRIP_JOINED", trip, friend, 1);
        mvc.perform(get("/api/notifications").with(TestUsers.login(friend))).andExpect(jsonPath("$", hasSize(0)));
        read(friend, "{\"ids\":[%d]}".formatted(mine)).andExpect(status().isNoContent());
        list().andExpect(jsonPath("$[0].read").value(false));
        mvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"ids\":[]}", "{\"ids\":[null]}", "{\"ids\":[\"가\"]}"})
    void 번호가_없으면_400이다(String body) throws Exception {
        read(me, body).andExpect(status().isBadRequest());
    }

    @Test
    void 최근_50개까지만_준다() throws Exception {
        for (int i = 1; i <= NotificationController.MAX + 1; i++) {
            insert("REVIEW_REQUEST", trip, null, i);
        }
        list().andExpect(jsonPath("$", hasSize(50)));
    }

    private void befriend() {
        jdbc.update("INSERT INTO friendships (requester_id, receiver_id, requested_at) VALUES (?, ?, now())", friend, me);
    }

    private int insert(String type, int target, Integer actor, int minutesAgo) {
        return jdbc.queryForObject("INSERT INTO notifications (user_id, type, target_id, actor_id, send_at)"
                + " VALUES (?, ?, ?, ?, now() - make_interval(mins => ?)) RETURNING id",
                Integer.class, me, type, target, actor, minutesAgo);
    }

    private ResultActions list() throws Exception {
        return mvc.perform(get("/api/notifications").with(TestUsers.login(me))).andExpect(status().isOk());
    }

    private ResultActions read(int user, String body) throws Exception {
        return mvc.perform(post("/api/notifications/read").with(TestUsers.login(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
