package com.rethere.list;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 장소와 작품은 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class ListTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int me;
    int place;
    int saved;

    @BeforeEach
    void 회원과_장소() throws Exception {
        me = TestUsers.member(jdbc);
        place = TestPlaces.place(jdbc, "보임");
        saved = JsonPath.read(lists().andReturn().getResponse().getContentAsString(), "$.lists[0].id");
    }

    @Test
    void 기본_목록은_처음부터_하나_있다() throws Exception {
        lists().andExpect(jsonPath("$.lists", hasSize(1))).andExpect(jsonPath("$.lists[0].id").value(saved))
                .andExpect(jsonPath("$.lists[0].name").value("저장한 곳"))
                .andExpect(jsonPath("$.lists[0].isDefault").value(true)).andExpect(jsonPath("$.places", hasSize(0)));
    }

    @Test
    void 저장하면_장소와_작품이_나오고_두_번_저장해도_하나다() throws Exception {
        TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품", null), place, "보임");
        TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "숨긴 지어낸 작품", null), place, "숨김");
        put(saved, place).andExpect(status().isNoContent());
        put(saved, place).andExpect(status().isNoContent());
        lists().andExpect(jsonPath("$.places", hasSize(1))).andExpect(jsonPath("$.places[0].placeId").value(place))
                .andExpect(jsonPath("$.places[0].name").value("지어낸 장소"))
                .andExpect(jsonPath("$.places[0].works[*].title", contains("지어낸 작품")));
    }

    @Test
    void 다른_목록에_넣으면_저장한_곳에도_들어가고_목록을_지워도_남는다() throws Exception {
        int trip = create("주말에 갈 곳");
        put(trip, place).andExpect(status().isNoContent());
        lists().andExpect(jsonPath("$.lists[0].placeIds", contains(place)))
                .andExpect(jsonPath("$.lists[1].placeIds", contains(place)));

        send(delete("/api/lists/" + trip)).andExpect(status().isNoContent());
        lists().andExpect(jsonPath("$.lists", hasSize(1))).andExpect(jsonPath("$.places", hasSize(1)));
    }

    @Test
    void 저장한_곳에서_빼면_다른_목록에서도_빠지고_다른_목록에서_빼면_거기서만_빠진다() throws Exception {
        int trip = create("주말에 갈 곳");
        put(trip, place);
        send(delete("/api/lists/{id}/places/{place}", trip, place)).andExpect(status().isNoContent());
        lists().andExpect(jsonPath("$.lists[0].placeIds", hasSize(1))).andExpect(jsonPath("$.lists[1].placeIds", hasSize(0)));

        put(trip, place);
        send(delete("/api/lists/{id}/places/{place}", saved, place)).andExpect(status().isNoContent());
        lists().andExpect(jsonPath("$.lists[0].placeIds", hasSize(0))).andExpect(jsonPath("$.lists[1].placeIds", hasSize(0)));
    }

    @Test
    void 기본_목록은_지울_수_없다() throws Exception {
        send(delete("/api/lists/" + saved)).andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\"", "\" \\u200b \"", "\"두\\n줄\"", "\"\\ud83d\"", "\"가가가가가가가가가가가가가가가가가가가가가\""})
    void 잘못된_이름은_400이다(String name) throws Exception {
        post(name).andExpect(status().isBadRequest());
    }

    @Test
    void 같은_이름은_내_목록에서만_409다() throws Exception {
        create(" 주말에 갈 곳 ");
        post("\"주말에 갈 곳\"").andExpect(status().isConflict());
        post("\"저장한 곳\"").andExpect(status().isConflict());
        me = TestUsers.member(jdbc);
        create("주말에 갈 곳");
    }

    @Test
    void 다른_사람의_목록은_없는_번호와_같다() throws Exception {
        put(saved, place);
        me = TestUsers.member(jdbc);
        lists().andExpect(jsonPath("$.places", hasSize(0)));
        for (int id : new int[] {saved, -1}) {
            put(id, place).andExpect(status().isNotFound());
            send(delete("/api/lists/" + id)).andExpect(status().isNotFound());
            send(delete("/api/lists/{id}/places/{place}", id, place)).andExpect(status().isNotFound());
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM list_places WHERE list_id = ?", Integer.class, saved)).isOne();
    }

    @Test
    void 숨긴_장소는_저장할_수_없고_나중에_숨기면_번호만_남고_뺄_수_있다() throws Exception {
        put(saved, TestPlaces.place(jdbc, "숨김")).andExpect(status().isNotFound());
        put(saved, -1).andExpect(status().isNotFound());

        TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품", null), place, "보임");
        put(saved, place);
        jdbc.update("UPDATE places SET visibility = '숨김', address = '지어낸 주소' WHERE id = ?", place);
        String body = lists().andExpect(jsonPath("$.places[0].placeId").value(place))
                .andExpect(jsonPath("$.places[0].works", hasSize(0))).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("지어낸");

        send(delete("/api/lists/{id}/places/{place}", saved, place)).andExpect(status().isNoContent());
        lists().andExpect(jsonPath("$.places", hasSize(0)));
    }

    @Test
    void 위치를_공개하지_않는_곳은_허용한_값만_준다() throws Exception {
        jdbc.update("UPDATE places SET location_visibility = 'HIDDEN', notice = '지어낸 안내', address = '지어낸 주소' WHERE id = ?",
                place);
        put(saved, place).andExpect(status().isNoContent());
        lists().andExpect(jsonPath("$.places[0].name").value("지어낸 장소"))
                .andExpect(jsonPath("$.places[0].address").value((Object) null));
    }

    @Test
    void 로그인하지_않으면_401이고_탈퇴하면_목록이_지워진다() throws Exception {
        mvc.perform(get("/api/lists")).andExpect(status().isUnauthorized());
        put(saved, place);
        send(delete("/api/me")).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lists WHERE id = ?", Integer.class, saved)).isZero();
    }

    private ResultActions lists() throws Exception {
        return send(get("/api/lists")).andExpect(status().isOk());
    }

    private int create(String name) throws Exception {
        return JsonPath.read(post("\"" + name + "\"").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions post(String name) throws Exception {
        return send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/lists")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":" + name + "}"));
    }

    private ResultActions put(int list, int placeId) throws Exception {
        return send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .put("/api/lists/{id}/places/{place}", list, placeId));
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(TestUsers.login(me)).with(csrf()));
    }
}
