package com.rethere.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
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

/** 장소와 작품은 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class ReviewCreateTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int me;
    int place;
    int work;

    @BeforeEach
    void 회원과_작품이_있는_장소() {
        me = TestUsers.member(jdbc);
        place = TestPlaces.place(jdbc, "보임");
        work = TestPlaces.work(jdbc, "지어낸 작품", null);
        TestPlaces.appearance(jdbc, work, place, "보임");
    }

    @Test
    void 리뷰를_쓰면_방문한_날짜로_확인_기록이_한_줄_생긴다() throws Exception {
        int id = created(body("\"tags\":[\"GOOD_MOOD\",\"GOOD_MOOD\"],\"content\":\" 첫 줄\\r\\n둘째 줄 \""));

        assertThat(jdbc.queryForMap("SELECT * FROM reviews WHERE id = ?", id))
                .containsEntry("user_id", me).containsEntry("place_id", place).containsEntry("trip_id", null)
                .containsEntry("visited_on", Date.valueOf("2026-05-01")).containsEntry("rating", 4)
                .containsEntry("content", "첫 줄\n둘째 줄").containsEntry("no_work", false);
        assertThat(jdbc.queryForList("SELECT work_id FROM review_works WHERE review_id = ?", Integer.class, id))
                .containsExactly(work);
        assertThat(jdbc.queryForList("SELECT tag FROM review_tags WHERE review_id = ?", String.class, id))
                .containsExactly("GOOD_MOOD");
        assertThat(jdbc.queryForMap("SELECT * FROM status_checks WHERE review_id = ?", id))
                .containsEntry("place_id", place).containsEntry("checked_on", Date.valueOf("2026-05-01"))
                .containsEntry("answer", "SAME").containsEntry("note", null).containsEntry("source", "REVIEW")
                .containsEntry("applied", false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"visitedOn", "rating", "status", "workIds", "placeId"})
    void 꼭_고르는_것을_빼면_등록되지_않는다(String field) throws Exception {
        write(body("\"%s\":null".formatted(field))).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM reviews", Integer.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\"rating\":0", "\"rating\":6", "\"rating\":4.5", "\"rating\":\"4\"", "\"status\":\"NOPE\"",
        "\"tags\":[\"NOPE\"]", "\"tags\":\"GOOD_MOOD\"", "\"tags\":[null]", "\"noWork\":true", "\"workIds\":[-1]",
        "\"workIds\":[\"1\"]", "\"visitedOn\":\"어제\"", "\"visitedOn\":20260501", "\"tripId\":\"1\"",
        "\"status\":\"OTHER\"", "\"status\":\"OTHER\",\"statusNote\":\"  \"",
        "\"status\":\"OTHER\",\"statusNote\":\"두\\n줄\"", "\"statusNote\":\"기타가 아닌데 적음\"", "\"content\":\"\\u0000\"",
    })
    void 잘못된_값은_400이다(String change) throws Exception {
        write(body(change)).andExpect(status().isBadRequest());
    }

    @Test
    void 오늘까지는_되고_내일은_안_된다() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        write(body("\"visitedOn\":\"%s\"".formatted(today))).andExpect(status().isCreated());
        write(body("\"visitedOn\":\"%s\"".formatted(today.plusDays(1)))).andExpect(status().isBadRequest());
    }

    @Test
    void 글은_500자_기타는_50자까지다() throws Exception {
        String other = "\"status\":\"OTHER\",\"statusNote\":\"%s\"";
        write(body("\"content\":\"%s\"".formatted("가".repeat(500)))).andExpect(status().isCreated());
        write(body("\"content\":\"%s\"".formatted("가".repeat(501)))).andExpect(status().isBadRequest());
        write(body(other.formatted("가".repeat(50)))).andExpect(status().isCreated());
        write(body(other.formatted("가".repeat(51)))).andExpect(status().isBadRequest());
    }

    @Test
    void 작품은_안_봤다고_고를_수_있다() throws Exception {
        int id = created(body("\"workIds\":[],\"noWork\":true"));
        assertThat(jdbc.queryForObject("SELECT no_work FROM reviews WHERE id = ?", Boolean.class, id)).isTrue();
    }

    @Test
    void 이_장소에서_찍지_않았거나_숨긴_작품은_고를_수_없다() throws Exception {
        int elsewhere = TestPlaces.work(jdbc, "다른 곳에서 찍은 지어낸 작품", null);
        int hidden = TestPlaces.work(jdbc, "숨긴 지어낸 작품", null);
        TestPlaces.appearance(jdbc, hidden, place, "숨김");
        write(body("\"workIds\":[%d,%d]".formatted(work, elsewhere))).andExpect(status().isBadRequest());
        write(body("\"workIds\":[%d]".formatted(hidden))).andExpect(status().isBadRequest());
    }

    @Test
    void 숨긴_장소는_없는_번호와_같이_404다() throws Exception {
        write(body("\"placeId\":" + TestPlaces.place(jdbc, "숨김"))).andExpect(status().isNotFound());
        write(body("\"placeId\":-1")).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"AREA_ONLY", "HIDDEN"})
    void 위치를_공개하지_않는_장소는_리뷰를_받지_않는다(String visibility) throws Exception {
        int closed = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET location_visibility = ?, notice = '지어낸 안내' WHERE id = ?", visibility, closed);
        write(body("\"placeId\":%d".formatted(closed))).andExpect(status().isConflict());
    }

    @Test
    void 참여한_여행에만_붙일_수_있다() throws Exception {
        int trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2026-05-01', 1)"
                + " RETURNING id", Integer.class);
        write(body("\"tripId\":" + trip)).andExpect(status().isNotFound());

        jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, 'OWNER', 'JOINED', now(), gen_random_uuid())", trip, me);
        int id = created(body("\"tripId\":" + trip));
        assertThat(jdbc.queryForObject("SELECT trip_id FROM reviews WHERE id = ?", Integer.class, id)).isEqualTo(trip);

        jdbc.update("DELETE FROM trips WHERE id = ?", trip);
        assertThat(jdbc.queryForMap("SELECT trip_id FROM reviews WHERE id = ?", id)).containsEntry("trip_id", null);
    }

    @Test
    void 가입을_끝낸_사람만_쓴다() throws Exception {
        mvc.perform(post("/api/reviews").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body("\"x\":1")))
                .andExpect(status().isUnauthorized());
        me = TestUsers.notJoined(jdbc);
        write(body("\"x\":1")).andExpect(status().isForbidden());
    }

    @Test
    void 탈퇴하면_리뷰는_지워지고_확인_기록은_날짜와_응답만_남는다() throws Exception {
        int id = created(body("\"status\":\"OTHER\",\"statusNote\":\"지어낸 한 줄\",\"tags\":[\"GOOD_MOOD\"]"));
        int check = jdbc.queryForObject("SELECT id FROM status_checks WHERE review_id = ?", Integer.class, id);

        mvc.perform(delete("/api/me").with(TestUsers.login(me)).with(csrf())).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM reviews WHERE id = ?", Integer.class, id)).isZero();
        assertThat(jdbc.queryForMap("SELECT * FROM status_checks WHERE id = ?", check))
                .containsEntry("review_id", null).containsEntry("note", null).containsEntry("answer", "OTHER")
                .containsEntry("checked_on", Date.valueOf("2026-05-01"));
    }

    /** 맞는 요청에 change를 덧붙인다. 같은 이름이 두 번 나오면 뒤의 것을 쓴다. */
    private String body(String change) {
        return "{\"placeId\":%d,\"visitedOn\":\"2026-05-01\",\"rating\":4,\"status\":\"SAME\",\"workIds\":[%d],%s}"
                .formatted(place, work, change);
    }

    private ResultActions write(String body) throws Exception {
        return mvc.perform(post("/api/reviews").with(TestUsers.login(me)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private int created(String body) throws Exception {
        return JsonPath.read(write(body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
                "$.id");
    }
}
