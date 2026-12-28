package com.rethere.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 리뷰 고치기와 지우기. 장소와 작품은 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class ReviewEditTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    int me;
    int place;
    int work;
    int id;

    @BeforeEach
    void 내가_쓴_리뷰() throws Exception {
        me = TestUsers.member(jdbc);
        place = TestPlaces.place(jdbc, "보임");
        work = work("지어낸 작품");
        id = JsonPath.read(send(post("/api/reviews"), body("\"tags\":[\"GOOD_MOOD\"],\"content\":\"처음 글\""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void 고치면_고친_값과_수정됨이_나온다() throws Exception {
        mine().andExpect(jsonPath("$[0].edited").value(false)).andExpect(jsonPath("$[0].tags", contains("GOOD_MOOD")));
        int other = work("다른 지어낸 작품");

        edit("\"visitedOn\":\"2026-06-01\",\"rating\":2,\"workIds\":[%d],\"tags\":[\"EASY_PARKING\"],\"content\":\"고친 글\""
                .formatted(other)).andExpect(status().isNoContent());

        mine().andExpect(jsonPath("$[0].edited").value(true)).andExpect(jsonPath("$[0].visitedOn").value("2026-06-01"))
                .andExpect(jsonPath("$[0].rating").value(2)).andExpect(jsonPath("$[0].content").value("고친 글"))
                .andExpect(jsonPath("$[0].tags", contains("EASY_PARKING")))
                .andExpect(jsonPath("$[0].works[*].id", contains(other)));
        atPlace().andExpect(jsonPath("$.items[0].edited").value(true))
                .andExpect(jsonPath("$.items[0].content").value("고친 글"));
    }

    @Test
    void 확인_기록과_마지막_확인일도_고친_값으로_바뀐다() throws Exception {
        assertThat(lastChecked()).isEqualTo("2026-05-01");
        edit("\"visitedOn\":\"2026-04-01\"").andExpect(status().isNoContent());
        assertThat(lastChecked()).isEqualTo("2026-04-01");

        edit("\"status\":\"OTHER\",\"statusNote\":\"지어낸 한 줄\"").andExpect(status().isNoContent());
        assertThat(lastChecked()).isNull();
        assertThat(jdbc.queryForMap("SELECT answer, note, applied FROM status_checks WHERE review_id = ?", id))
                .containsEntry("answer", "OTHER").containsEntry("note", "지어낸 한 줄").containsEntry("applied", false);

        edit("\"x\":1").andExpect(status().isNoContent());
        assertThat(lastChecked()).isEqualTo("2026-05-01");
    }

    @Test
    void 글만_고치면_관리자가_확인한_결과는_그대로이고_응답을_고치면_다시_확인한다() throws Exception {
        edit("\"status\":\"CHANGED\"");
        jdbc.update("UPDATE status_checks SET applied = true WHERE review_id = ?", id);

        edit("\"status\":\"CHANGED\",\"content\":\"글만 고침\"").andExpect(status().isNoContent());
        assertThat(applied()).isTrue();
        edit("\"status\":\"GONE\"").andExpect(status().isNoContent());
        assertThat(applied()).isFalse();
    }

    @Test
    void 나중에_숨긴_작품은_고쳐도_남고_작품은_안_봤다고_하면_모두_빠진다() throws Exception {
        int other = work("다른 지어낸 작품");
        jdbc.update("UPDATE appearances SET visibility = '숨김' WHERE work_id = ?", work);
        entities.clear();
        edit("\"workIds\":[%d]".formatted(other)).andExpect(status().isNoContent());
        assertThat(works()).isEqualTo(2);
        edit("\"workIds\":[],\"noWork\":true").andExpect(status().isNoContent());
        assertThat(works()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"rating\":4.5", "\"status\":null", "\"workIds\":[-1]", "\"visitedOn\":\"2999-01-01\""})
    void 잘못된_값은_400이다(String change) throws Exception {
        edit(change).andExpect(status().isBadRequest());
    }

    @Test
    void 지우면_장소와_내_기록에서_사라지고_확인_기록은_남는다() throws Exception {
        remove().andExpect(status().isNoContent());

        mine().andExpect(jsonPath("$", hasSize(0)));
        atPlace().andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.items", hasSize(0)));
        assertThat(applied()).isTrue();
        assertThat(lastChecked()).isEqualTo("2026-05-01");
        remove().andExpect(status().isNotFound());
        edit("\"x\":1").andExpect(status().isNotFound());
    }

    @Test
    void 다른_사람의_리뷰는_없는_번호와_같다() throws Exception {
        int owner = me;
        me = TestUsers.member(jdbc);
        edit("\"rating\":1").andExpect(status().isNotFound());
        remove().andExpect(status().isNotFound());
        mvc.perform(delete("/api/reviews/" + id).with(csrf())).andExpect(status().isUnauthorized());
        me = owner;
        mine().andExpect(jsonPath("$[0].rating").value(4)).andExpect(jsonPath("$[0].edited").value(false));
    }

    @Test
    void 나중에_숨긴_장소의_리뷰는_고칠_수_없고_지울_수는_있다() throws Exception {
        jdbc.update("UPDATE places SET location_visibility = 'AREA_ONLY', notice = '지어낸 안내' WHERE id = ?", place);
        entities.clear();
        edit("\"rating\":1").andExpect(status().isConflict());
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);
        entities.clear();
        edit("\"rating\":1").andExpect(status().isNotFound());
        remove().andExpect(status().isNoContent());
    }

    private int work(String title) {
        int added = TestPlaces.work(jdbc, title, null);
        TestPlaces.appearance(jdbc, added, place, "보임");
        return added;
    }

    private String lastChecked() {
        return jdbc.queryForObject("SELECT last_checked_on::text FROM place_status WHERE place_id = ?", String.class, place);
    }

    private boolean applied() {
        return jdbc.queryForObject("SELECT applied FROM status_checks WHERE review_id = ?", Boolean.class, id);
    }

    private int works() {
        return jdbc.queryForObject("SELECT count(*) FROM review_works WHERE review_id = ?", Integer.class, id);
    }

    private ResultActions mine() throws Exception {
        return send(get("/api/me/reviews"), "").andExpect(status().isOk());
    }

    private ResultActions atPlace() throws Exception {
        return mvc.perform(get("/api/places/" + place + "/reviews")).andExpect(status().isOk());
    }

    private ResultActions edit(String change) throws Exception {
        return send(patch("/api/reviews/" + id), body(change));
    }

    private ResultActions remove() throws Exception {
        return send(delete("/api/reviews/" + id), "");
    }

    /** 맞는 요청에 change를 덧붙인다. 같은 이름이 두 번 나오면 뒤의 것을 쓴다. */
    private String body(String change) {
        return "{\"placeId\":%d,\"visitedOn\":\"2026-05-01\",\"rating\":4,\"status\":\"SAME\",\"workIds\":[%d],%s}"
                .formatted(place, work, change);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.with(TestUsers.login(me)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
