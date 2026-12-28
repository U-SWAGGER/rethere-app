package com.rethere.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 여행과 장소는 모두 지어낸 것이다. 여행은 2026년 3월 10일부터 사흘이고, 첫날에 두 곳을 간다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class ReviewRequestsTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    /** 첫날의 다음 날 오후 1시 (한국 시각). */
    private static final Instant DUE = Instant.parse("2026-03-11T04:00:00Z");

    @Autowired
    ReviewRequests requests;

    @Autowired
    NotificationSender sender;

    @Autowired
    ScheduledTaskHolder scheduled;

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    int me;
    int friend;
    int trip;
    int first;
    int second;

    @BeforeEach
    void 두_사람의_여행() {
        me = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        trip = trip();
        join(trip, me, "OWNER", "JOINED");
        join(trip, friend, "MEMBER", "JOINED");
        first = add(1, TestPlaces.place(jdbc, "보임"));
        second = add(1, TestPlaces.place(jdbc, "보임"));
    }

    @Test
    void 다음_날_오후_1시가_되어야_일행마다_하나로_묶어_보낸다() {
        send(DUE.minusSeconds(1));
        assertThat(sentTo()).isEmpty();

        send(DUE);
        assertThat(sentTo()).containsExactlyInAnyOrder(me, friend);
        assertThat(jdbc.queryForList("SELECT DISTINCT send_at FROM notifications", OffsetDateTime.class))
                .extracting(OffsetDateTime::toInstant).containsExactly(DUE);
        assertThat(jdbc.queryForList("SELECT DISTINCT type || target_id FROM notifications", String.class))
                .containsExactly("REVIEW_REQUEST" + trip);
    }

    @Test
    void 서버를_다시_켜도_두_번_가지_않고_늦게_켜도_하루_안이면_간다() {
        send(DUE.plusSeconds(23 * 3600));
        send(DUE.plusSeconds(24 * 3600 - 1));
        assertThat(sentTo()).containsExactlyInAnyOrder(me, friend);

        jdbc.update("DELETE FROM notifications");
        send(DUE.plusSeconds(24 * 3600));
        assertThat(sentTo()).isEmpty();
    }

    @Test
    void 날마다_따로_보낸다() {
        add(2, TestPlaces.place(jdbc, "보임"));
        send(DUE);
        send(DUE.plusSeconds(24 * 3600));
        send(DUE.plusSeconds(48 * 3600));
        assertThat(sentTo()).containsExactlyInAnyOrder(me, me, friend, friend);
    }

    @Test
    void 그날의_리뷰를_모두_쓴_사람에게는_보내지_않는다() {
        review(me, first, trip, "2026-03-10");
        review(me, second, null, "2026-03-10");
        review(friend, first, trip, "2026-03-10");
        // 예전에 다녀와서 쓴 리뷰와 지운 리뷰는 이 여행의 리뷰가 아니다
        review(friend, second, null, "2025-03-10");
        jdbc.update("UPDATE reviews SET deleted_at = now() WHERE id = ?", review(friend, second, trip, "2026-03-10"));

        send(DUE);
        assertThat(sentTo()).containsExactly(friend);
    }

    @Test
    void 일정에서_뺐거나_날짜를_안_정한_곳과_지운_여행은_보내지_않는다() {
        jdbc.update("DELETE FROM trip_places WHERE place_id = ?", first);
        jdbc.update("UPDATE trip_places SET day = NULL WHERE place_id = ?", second);
        jdbc.update("INSERT INTO trip_places (trip_id, day, position, name, kind) VALUES (?, 1, 9, '지어낸 숙소', 'LODGING')", trip);
        send(DUE);
        assertThat(sentTo()).isEmpty();

        jdbc.update("UPDATE trip_places SET day = 1 WHERE place_id = ?", second);
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        send(DUE);
        assertThat(sentTo()).isEmpty();
    }

    @Test
    void 리뷰를_받지_않는_장소와_없어진_장소만_있으면_보내지_않는다() {
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", first);
        jdbc.update("UPDATE places SET visibility = '없어진 촬영지' WHERE id = ?", second);
        int closed = add(1, TestPlaces.place(jdbc, "보임"));
        jdbc.update("UPDATE places SET location_visibility = 'HIDDEN', notice = '지어낸 안내' WHERE id = ?", closed);
        send(DUE);
        assertThat(sentTo()).isEmpty();
    }

    @Test
    void 나갔거나_초대만_받은_사람에게는_보내지_않는다() {
        jdbc.update("UPDATE trip_members SET status = 'LEFT' WHERE user_id = ?", friend);
        join(trip, TestUsers.member(jdbc), "MEMBER", "INVITED");
        send(DUE);
        assertThat(sentTo()).containsExactly(me);
    }

    @Test
    void 끈_사람에게는_보내지_않고_다시_켜면_보낸다() throws Exception {
        settings().andExpect(jsonPath("$.reviewRequest").value(true));
        change("{\"reviewRequest\":false}").andExpect(status().isNoContent());
        settings().andExpect(jsonPath("$.reviewRequest").value(false)).andExpect(jsonPath("$.tripEdited").value(true));
        send(DUE);
        assertThat(sentTo()).containsExactly(friend);

        change("{\"reviewRequest\":true}").andExpect(status().isNoContent());
        settings().andExpect(jsonPath("$.reviewRequest").value(true));
        send(DUE);
        assertThat(sentTo()).containsExactlyInAnyOrder(me, friend);
    }

    @Test
    void 일정_수정_알림도_따로_끈다() throws Exception {
        change("{\"tripEdited\":false}").andExpect(status().isNoContent());
        settings().andExpect(jsonPath("$.reviewRequest").value(true)).andExpect(jsonPath("$.tripEdited").value(false));
        for (int user : List.of(me, friend)) {
            sender.send(user, NotificationType.TRIP_EDITED, trip, TestUsers.member(jdbc));
        }
        assertThat(sentTo()).containsExactly(friend);

        change("{\"reviewRequest\":false}").andExpect(status().isNoContent());
        settings().andExpect(jsonPath("$.reviewRequest").value(false)).andExpect(jsonPath("$.tripEdited").value(false));
    }

    @Test
    void 설정은_로그인해야_하고_값이_없으면_400이다() throws Exception {
        change("{}").andExpect(status().isBadRequest());
        mvc.perform(get("/api/me/notification-settings")).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/me/notification-settings").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reviewRequest\":false}")).andExpect(status().isUnauthorized());
    }

    @Test
    void 알림에는_받은_사람의_기록_키가_있다() throws Exception {
        send(DUE);
        for (int user : List.of(me, friend)) {
            String key = jdbc.queryForObject("SELECT record_key::text FROM trip_members WHERE user_id = ?",
                    String.class, user);
            mvc.perform(get("/api/notifications").with(TestUsers.login(user)))
                    .andExpect(jsonPath("$[0].type").value("REVIEW_REQUEST"))
                    .andExpect(jsonPath("$[0].logKey").value(key));
        }
    }

    @Test
    void 일분마다_스스로_돈다() {
        assertThat(scheduled.getScheduledTasks()).anyMatch(t -> t.toString().contains("ReviewRequests.send"));
    }

    private void send(Instant now) {
        entities.clear();
        requests.send(now);
    }

    private List<Integer> sentTo() {
        return jdbc.queryForList("SELECT user_id FROM notifications", Integer.class);
    }

    private ResultActions settings() throws Exception {
        return mvc.perform(get("/api/me/notification-settings").with(TestUsers.login(me)));
    }

    private ResultActions change(String body) throws Exception {
        return mvc.perform(patch("/api/me/notification-settings").with(TestUsers.login(me)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private int trip() {
        return jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2026-03-10', 3)"
                + " RETURNING id", Integer.class);
    }

    private void join(int tripId, int user, String role, String status) {
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, now(), gen_random_uuid())", tripId, user, role, status);
    }

    private int add(int day, int placeId) {
        jdbc.update("INSERT INTO trip_places (trip_id, day, position, place_id) VALUES (?, ?, 1, ?)", trip, day, placeId);
        return placeId;
    }

    private int review(int user, int placeId, Integer tripId, String visitedOn) {
        return jdbc.queryForObject("INSERT INTO reviews (user_id, place_id, trip_id, visited_on, rating, no_work)"
                + " VALUES (?, ?, ?, ?::date, 5, false) RETURNING id", Integer.class, user, placeId, tripId, visitedOn);
    }
}
