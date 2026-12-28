package com.rethere.review;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import jakarta.persistence.EntityManager;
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

/** 장소와 좌표, 작품은 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class MyReviewTest {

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

    @BeforeEach
    void 회원과_작품이_있는_장소() {
        me = TestUsers.member(jdbc);
        place = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET latitude = 1.5, longitude = 2.5 WHERE id = ?", place);
        work = TestPlaces.work(jdbc, "지어낸 작품", null);
        TestPlaces.appearance(jdbc, work, place, "보임");
    }

    @Test
    void 최근에_방문한_것부터_내_것만_준다() throws Exception {
        int old = write("2026-04-01");
        int recent = write("2026-06-01");
        int deleted = write("2026-07-01");
        jdbc.update("UPDATE reviews SET deleted_at = now() WHERE id = ?", deleted);
        int other = TestUsers.member(jdbc);

        list(me).andExpect(jsonPath("$[*].id", contains(recent, old)))
                .andExpect(jsonPath("$[0].visitedOn").value("2026-06-01")).andExpect(jsonPath("$[0].rating").value(4))
                .andExpect(jsonPath("$[0].status").value("OTHER")).andExpect(jsonPath("$[0].statusNote").value("지어낸 한 줄"))
                .andExpect(jsonPath("$[0].content").value("지어낸 글")).andExpect(jsonPath("$[0].noWork").value(false))
                .andExpect(jsonPath("$[0].works[*].title", contains("지어낸 작품")))
                .andExpect(jsonPath("$[0].place.placeId").value(place))
                .andExpect(jsonPath("$[0].place.name").value("지어낸 장소"))
                .andExpect(jsonPath("$[0].place.latitude").value(1.5));
        list(other).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/me/reviews")).andExpect(status().isUnauthorized());
    }

    @Test
    void 나중에_숨긴_장소는_이름과_위치와_작품_없이_내가_적은_것만_남는다() throws Exception {
        write("2026-04-01");
        change("visibility = '숨김'");
        list(me).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].place").value(nullValue()))
                .andExpect(jsonPath("$[0].works", hasSize(0))).andExpect(jsonPath("$[0].content").value("지어낸 글"))
                .andExpect(content().string(not(containsString("지어낸 장소"))))
                .andExpect(content().string(not(containsString("지어낸 작품"))));
    }

    @Test
    void 나중에_위치를_공개하지_않게_된_장소는_좌표가_없다() throws Exception {
        write("2026-04-01");
        change("location_visibility = 'AREA_ONLY', notice = '지어낸 안내', latitude = NULL, longitude = NULL");
        list(me).andExpect(jsonPath("$[0].place.name").value("지어낸 장소"))
                .andExpect(jsonPath("$[0].place.latitude").value(nullValue()))
                .andExpect(jsonPath("$[0].place.longitude").value(nullValue()));
    }

    @Test
    void 나중에_숨긴_작품은_나오지_않는다() throws Exception {
        write("2026-04-01");
        jdbc.update("UPDATE appearances SET visibility = '숨김' WHERE place_id = ?", place);
        list(me).andExpect(jsonPath("$[0].works", hasSize(0))).andExpect(jsonPath("$[0].noWork").value(false));
    }

    private void change(String set) {
        jdbc.update("UPDATE places SET " + set + " WHERE id = ?", place);
        // 시험은 한 트랜잭션이라 JPA가 읽어 둔 값이 남는다
        entities.clear();
    }

    private ResultActions list(int user) throws Exception {
        return mvc.perform(get("/api/me/reviews").with(TestUsers.login(user))).andExpect(status().isOk());
    }

    private int write(String visitedOn) throws Exception {
        String body = """
                {"placeId":%d,"visitedOn":"%s","rating":4,"status":"OTHER","statusNote":"지어낸 한 줄","workIds":[%d],"content":"지어낸 글"}
                """.formatted(place, visitedOn, work);
        return JsonPath.read(mvc.perform(post("/api/reviews").with(TestUsers.login(me)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }
}
