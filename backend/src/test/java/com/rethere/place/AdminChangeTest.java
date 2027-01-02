package com.rethere.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.CopiedDb;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import java.util.Map;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** 바뀐 기록과 되돌리기. 저장할 때마다 시각이 달라야 해서 시험을 한 트랜잭션으로 묶지 않는다. 장소는 지어낸 값이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdminChangeTest {

    @Container
    @ServiceConnection
    static final CopiedDb DB = new CopiedDb();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int admin;
    int place;

    @BeforeEach
    void 관리자와_장소() {
        admin = TestUsers.admin(jdbc);
        place = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET address = '지어낸시 옛동', needs_new_address = true WHERE id = ?", place);
    }

    @Test
    void 관리자만_보고_되돌린다() throws Exception {
        change("{\"name\":\"바꾼 이름\"}");
        int member = TestUsers.member(jdbc);
        String undo = "/api/admin/changes/" + id(0) + "/undo";

        mvc.perform(get("/api/admin/changes?placeId=" + place)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/changes?placeId=" + place).with(TestUsers.login(member)))
                .andExpect(status().isForbidden());
        mvc.perform(post(undo).with(TestUsers.login(member)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(undo).with(TestUsers.login(admin))).andExpect(status().isForbidden());
        assertThat(now()).containsEntry("name", "바꾼 이름");
    }

    @Test
    void 한_번에_고친_것도_항목마다_나오고_최근_것이_앞이다() throws Exception {
        change("{\"name\":\"바꾼 이름\",\"address\":\"지어낸시 새동 1\"}");
        change("{\"state\":\"없어진 촬영지\"}");
        change("{\"state\":\"자유\"}");

        list().andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].field").value("STATE")).andExpect(jsonPath("$[0].who").value("지어낸 관리자"))
                .andExpect(jsonPath("$[0].before").value("없어진 촬영지")).andExpect(jsonPath("$[0].after").value("자유"))
                // 출입은 바꾸지 않았지만 그때의 상태로 보여준다
                .andExpect(jsonPath("$[1].before").value("모름")).andExpect(jsonPath("$[1].after").value("없어진 촬영지"))
                .andExpect(jsonPath("$[?(@.field == 'NAME')].before").value("지어낸 장소"))
                .andExpect(jsonPath("$[?(@.field == 'ADDRESS')].after").value("지어낸시 새동 1"));
    }

    @Test
    void 되돌리면_함께_바뀐_칸이_모두_돌아오고_새_기록이_남는다() throws Exception {
        Map<String, Object> first = now();
        change("{\"address\":\"지어낸시 새동 1\"}");
        change("{\"state\":\"없어진 촬영지\"}");

        undo(id(0), false).andExpect(status().isNoContent());
        undo(id("ADDRESS"), false).andExpect(status().isNoContent());

        // 옛 행정구역 표시와 존재까지 처음과 같다
        assertThat(now()).isEqualTo(first);
        list().andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].field").value("ADDRESS"))
                .andExpect(jsonPath("$[0].before").value("지어낸시 새동 1"))
                .andExpect(jsonPath("$[0].after").value("지어낸시 옛동"))
                // 되돌린 것을 다시 되돌릴 수 있고, 이미 되돌린 기록에는 할 일이 없다
                .andExpect(jsonPath("$[0].canUndo").value(true)).andExpect(jsonPath("$[3].canUndo").value(false));
        undo(id(0), false).andExpect(status().isNoContent());
        assertThat(now()).containsEntry("address", "지어낸시 새동 1").containsEntry("needs_new_address", false);
    }

    @Test
    void 그_뒤에_또_고쳤으면_409이고_다시_보내면_되돌린다() throws Exception {
        change("{\"state\":\"통제\"}");
        change("{\"state\":\"없어진 촬영지\"}");
        int old = id(1);

        undo(old, false).andExpect(status().isConflict());
        list().andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].after").value("없어진 촬영지"));

        undo(old, true).andExpect(status().isNoContent());
        list().andExpect(jsonPath("$[0].before").value("없어진 촬영지")).andExpect(jsonPath("$[0].after").value("모름"));
        assertThat(now()).containsEntry("visibility", "보임").containsEntry("existence", "모름");
    }

    @Test
    void 공식을_뗀_것을_되돌리면_다시_공식이다() throws Exception {
        jdbc.update("UPDATE places SET check_icon = '자동' WHERE id = ?", place);
        int source = officialSource();
        change("{\"check\":\"UNVERIFIED\"}");
        list().andExpect(jsonPath("$[0].field").value("CHECK")).andExpect(jsonPath("$[0].before").value("자동"))
                .andExpect(jsonPath("$[0].after").value("없음")).andExpect(jsonPath("$[0].canUndo").value(true));

        undo(id(0), false).andExpect(status().isNoContent());
        assertThat(icon()).isEqualTo("자동");

        // 공식 자료가 없어졌으면 되돌리기로도 공식을 붙일 수 없다
        change("{\"check\":\"UNVERIFIED\"}");
        jdbc.update("DELETE FROM sources WHERE id = ?", source);
        list().andExpect(jsonPath("$[0].canUndo").value(false));
        undo(id(0), true).andExpect(status().isBadRequest());
        assertThat(icon()).isEqualTo("없음");
    }

    @Test
    void 비공식을_뗀_것을_되돌린다() throws Exception {
        change("{\"check\":\"UNOFFICIAL\"}");
        change("{\"check\":\"UNVERIFIED\"}");

        undo(id(0), false).andExpect(status().isNoContent());
        assertThat(icon()).isEqualTo("관리자");
        // 공식 자료가 생기면 비공식으로 되돌릴 수 없다
        change("{\"check\":\"UNVERIFIED\"}");
        officialSource();
        undo(id(0), false).andExpect(status().isBadRequest());
    }

    private String icon() {
        return jdbc.queryForObject("SELECT check_icon FROM places WHERE id = ?", String.class, place);
    }

    private int officialSource() {
        int appearance = TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품", null), place, "보임");
        return jdbc.queryForObject("INSERT INTO sources (appearance_id, url, source_type, is_official)"
                + " VALUES (?, 'https://example.com', '공식', true) RETURNING id", Integer.class, appearance);
    }

    @Test
    void 다른_항목을_고친_것은_상관없다() throws Exception {
        change("{\"name\":\"바꾼 이름\"}");
        int name = id(0);
        change("{\"state\":\"통제\"}");

        undo(name, false).andExpect(status().isNoContent());
        assertThat(now()).containsEntry("name", "지어낸 장소").containsEntry("access", "통제");
    }

    @Test
    void 숨긴_위치는_어떤_방법으로도_되돌릴_수_없다() throws Exception {
        change("{\"address\":\"지어낸시 비밀로 77\"}");
        int address = id(0);
        hideLocation();

        String body = list().andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("비밀로").doesNotContain("옛동");
        list().andExpect(jsonPath("$[?(@.field == 'ADDRESS' && @.masked == false)]").isEmpty())
                .andExpect(jsonPath("$[?(@.canUndo == true)]").isEmpty());
        for (Object id : JsonPath.<java.util.List<Object>>read(body, "$[*].id")) {
            undo((Integer) id, true).andExpect(status().isBadRequest());
        }
        // 다시 공개해도 가린 값은 돌아오지 않는다
        locate("EXACT", null);
        undo(address, true).andExpect(status().isBadRequest());
        assertThat(now()).containsEntry("address", "지어낸시 가짜동");
    }

    @Test
    void 위치를_숨긴_동안에는_그_뒤의_주소도_되돌리지_않는다() throws Exception {
        hideLocation();
        locate("EXACT", null);
        change("{\"address\":\"지어낸시 새동 1\"}");
        int address = id(0);
        jdbc.update("UPDATE places SET address = '지어낸시 가짜동', location_visibility = 'AREA_ONLY' WHERE id = ?", place);

        undo(address, true).andExpect(status().isBadRequest());
        assertThat(now()).containsEntry("address", "지어낸시 가짜동");
    }

    @Test
    void 숨긴_장소는_상태를_되돌려도_숨긴_채다() throws Exception {
        change("{\"state\":\"없어진 촬영지\"}");
        int gone = id(0);
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);

        undo(gone, true).andExpect(status().isNoContent());
        assertThat(now()).containsEntry("visibility", "숨김").containsEntry("existence", "모름");
        mvc.perform(get("/api/places/" + place)).andExpect(status().isNotFound());
    }

    @Test
    void 고친_사람이_탈퇴해도_기록이_나오고_없는_번호는_404다() throws Exception {
        change("{\"name\":\"바꾼 이름\"}");
        jdbc.update("DELETE FROM users WHERE id = ?", admin);
        admin = TestUsers.admin(jdbc);

        list().andExpect(jsonPath("$[0].who").isEmpty()).andExpect(jsonPath("$[0].before").value("지어낸 장소"));
        undo(-1, false).andExpect(status().isNotFound());
        as(get("/api/admin/changes?placeId=-1")).andExpect(status().isNotFound());
    }

    private void hideLocation() throws Exception {
        locate("AREA_ONLY", "지어낸시 가짜동");
    }

    private void locate(String visibility, String address) throws Exception {
        as(put("/api/admin/places/" + place + "/location").contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"%s\",\"address\":%s,\"notice\":\"지어낸 안내\"}".formatted(visibility,
                        address == null ? "null" : "\"" + address + "\""))).andExpect(status().isOk());
    }

    private void change(String body) throws Exception {
        as(patch("/api/admin/places/" + place).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    private ResultActions undo(int id, boolean force) throws Exception {
        return as(post("/api/admin/changes/" + id + "/undo" + (force ? "?force=true" : "")));
    }

    private ResultActions list() throws Exception {
        return as(get("/api/admin/changes?placeId=" + place)).andExpect(status().isOk());
    }

    /** 최근 것부터 몇 번째인지로 찾는다. */
    private int id(int index) throws Exception {
        return JsonPath.read(list().andReturn().getResponse().getContentAsString(), "$[" + index + "].id");
    }

    private int id(String field) throws Exception {
        return JsonPath.<java.util.List<Integer>>read(list().andReturn().getResponse().getContentAsString(),
                "$[?(@.field == '" + field + "')].id").getFirst();
    }

    private ResultActions as(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(TestUsers.login(admin)).with(csrf()));
    }

    private Map<String, Object> now() {
        return jdbc.queryForMap("SELECT p.name, p.address, p.needs_new_address, p.visibility,"
                + " COALESCE(s.existence, '모름') AS existence, COALESCE(s.access, '모름') AS access"
                + " FROM places p LEFT JOIN place_status s ON s.place_id = p.id WHERE p.id = ?", place);
    }
}
