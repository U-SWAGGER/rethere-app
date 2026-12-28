package com.rethere.place;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.List;
import java.util.Map;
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

/** 달라진 곳 확인하기. 장소와 작품은 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class AdminCheckTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int admin;
    int writer;
    int place;
    int work;

    @BeforeEach
    void 장소와_사람() {
        admin = TestUsers.admin(jdbc);
        writer = TestUsers.member(jdbc);
        place = TestPlaces.place(jdbc, "보임");
        work = TestPlaces.work(jdbc, "지어낸 작품", null);
        TestPlaces.appearance(jdbc, work, place, "보임");
    }

    @Test
    void 관리자만_보고_처리한다() throws Exception {
        int check = check(review("CHANGED", null, "2026-05-01"));
        String url = "/api/admin/checks/" + check + "/resolve";
        var body = post(url).contentType(MediaType.APPLICATION_JSON).content("{\"state\":null}");

        mvc.perform(get("/api/admin/checks")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/checks").with(TestUsers.login(writer))).andExpect(status().isForbidden());
        mvc.perform(body.with(TestUsers.login(admin))).andExpect(status().isForbidden());
        send(writer, post(url), "{\"state\":null}").andExpect(status().isForbidden());
        assertThat(row(check)).containsEntry("handled", false);
    }

    @Test
    void 그대로예요를_뺀_응답이_먼저_들어온_것부터_나온다() throws Exception {
        review("SAME", null, "2026-05-01");
        int changed = check(review("CHANGED", null, "2026-05-03"));
        int other = check(review("OTHER", "지어낸 한 줄", "2026-05-02"));

        assertThat(ids()).containsExactly(changed, other);
        list().andExpect(jsonPath(at(changed) + ".placeName").value("지어낸 장소"))
                .andExpect(jsonPath(at(changed) + ".state").value("모름"))
                .andExpect(jsonPath(at(changed) + ".open").value(true))
                .andExpect(jsonPath(at(changed) + ".content").value("지어낸 글"))
                .andExpect(jsonPath(at(changed) + ".checkedOn").value("2026-05-03"))
                .andExpect(jsonPath(at(other) + ".note").value("지어낸 한 줄"));
    }

    @Test
    void 반영하면_상태와_확인일이_바뀌고_이력이_남고_목록에서_사라진다() throws Exception {
        int check = check(review("CHANGED", null, "2026-05-01"));
        assertThat(lastChecked()).isNull();

        resolve(check, "\"통제\"").andExpect(status().isNoContent());

        assertThat(ids()).isEmpty();
        assertThat(row(check)).containsEntry("handled", true).containsEntry("applied", true);
        assertThat(lastChecked()).isEqualTo("2026-05-01");
        assertThat(jdbc.queryForMap("SELECT user_id, old_value, new_value FROM change_logs WHERE row_id = ?"
                + " AND table_name = 'place_status' AND column_name = 'access'", place))
                .containsEntry("user_id", admin).containsEntry("old_value", "모름").containsEntry("new_value", "통제");
    }

    @Test
    void 그대로_두면_상태도_확인일도_이력도_그대로이고_처리한_것으로_남는다() throws Exception {
        int check = check(review("GONE", null, "2026-05-01"));

        resolve(check, "null").andExpect(status().isNoContent());

        assertThat(ids()).isEmpty();
        assertThat(row(check)).containsEntry("handled", true).containsEntry("applied", false);
        assertThat(lastChecked()).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM change_logs WHERE row_id = ?", Integer.class, place)).isZero();
        resolve(check, "\"통제\"").andExpect(status().isConflict());
    }

    @Test
    void 없어진_촬영지로_바꿔도_촬영_사실은_남는다() throws Exception {
        List<Map<String, Object>> before = jdbc.queryForList("SELECT * FROM appearances WHERE place_id = ?", place);

        resolve(check(review("GONE", null, "2026-05-01")), "\"없어진 촬영지\"").andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT visibility FROM places WHERE id = ?", String.class, place))
                .isEqualTo("없어진 촬영지");
        assertThat(jdbc.queryForList("SELECT * FROM appearances WHERE place_id = ?", place)).isEqualTo(before).hasSize(1);
    }

    @Test
    void 이미_그_상태여도_확인일은_반영한다() throws Exception {
        resolve(check(review("GONE", null, "2026-05-01")), "\"없어진 촬영지\"").andExpect(status().isNoContent());
        int logs = jdbc.queryForObject("SELECT count(*) FROM change_logs WHERE row_id = ?", Integer.class, place);

        resolve(check(review("GONE", null, "2026-05-09")), "\"없어진 촬영지\"").andExpect(status().isNoContent());

        assertThat(lastChecked()).isEqualTo("2026-05-09");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM change_logs WHERE row_id = ?", Integer.class, place))
                .isEqualTo(logs);
    }

    @Test
    void 글만_고치면_처리한_채이고_응답을_고치면_다시_나온다() throws Exception {
        int review = review("CHANGED", null, "2026-05-01");
        int check = check(review);
        resolve(check, "null").andExpect(status().isNoContent());

        edit(review, "CHANGED", "2026-05-01", "고친 글");
        assertThat(ids()).isEmpty();
        edit(review, "GONE", "2026-05-01", "고친 글");
        assertThat(ids()).containsExactly(check);
        edit(review, "SAME", "2026-05-01", "고친 글");
        assertThat(ids()).isEmpty();
        resolve(check, "\"통제\"").andExpect(status().isConflict());
    }

    @Test
    void 리뷰를_지우거나_탈퇴해도_응답은_남고_글은_나오지_않는다() throws Exception {
        int review = review("OTHER", "지어낸 한 줄", "2026-05-01");
        int check = check(review);

        send(writer, delete("/api/reviews/" + review), "").andExpect(status().isNoContent());
        list().andExpect(jsonPath(at(check) + ".content").value((Object) null));
        send(writer, delete("/api/me"), "").andExpect(status().isNoContent());
        list().andExpect(jsonPath(at(check) + ".note").value((Object) null));
        resolve(check, "\"통제\"").andExpect(status().isNoContent());
        assertThat(lastChecked()).isEqualTo("2026-05-01");
    }

    @Test
    void 숨긴_장소도_나오고_상태를_바꿔도_숨긴_채다() throws Exception {
        int check = check(review("CHANGED", null, "2026-05-01"));
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);

        list().andExpect(jsonPath(at(check) + ".open").value(false));
        resolve(check, "\"자유\"").andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT visibility FROM places WHERE id = ?", String.class, place)).isEqualTo("숨김");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"state\":\"숨김\"}", "{\"state\":1}", "{\"state\":null,\"x\":1}", "[]"})
    void 잘못된_값은_400이다(String body) throws Exception {
        int check = check(review("CHANGED", null, "2026-05-01"));
        send(admin, post("/api/admin/checks/" + check + "/resolve"), body).andExpect(status().isBadRequest());
    }

    @Test
    void 없는_번호는_404다() throws Exception {
        resolve(-1, "null").andExpect(status().isNotFound());
    }

    private int review(String answer, String note, String date) throws Exception {
        return JsonPath.read(send(writer, post("/api/reviews"), body(answer, note, date, "지어낸 글"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void edit(int review, String answer, String date, String content) throws Exception {
        send(writer, patch("/api/reviews/" + review), body(answer, null, date, content)).andExpect(status().isNoContent());
    }

    private String body(String answer, String note, String date, String content) {
        return """
                {"placeId":%d,"visitedOn":"%s","rating":4,"status":"%s","statusNote":%s,"workIds":[%d],"content":"%s"}
                """.formatted(place, date, answer, note == null ? "null" : "\"" + note + "\"", work, content);
    }

    private int check(int review) {
        return jdbc.queryForObject("SELECT id FROM status_checks WHERE review_id = ?", Integer.class, review);
    }

    private Map<String, Object> row(int check) {
        return jdbc.queryForMap("SELECT handled, applied FROM status_checks WHERE id = ?", check);
    }

    private String lastChecked() {
        return jdbc.queryForList("SELECT last_checked_on::text FROM place_status WHERE place_id = ?", String.class, place)
                .stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private ResultActions resolve(int check, String state) throws Exception {
        return send(admin, post("/api/admin/checks/" + check + "/resolve"), "{\"state\":" + state + "}");
    }

    private ResultActions list() throws Exception {
        return send(admin, get("/api/admin/checks"), "").andExpect(status().isOk());
    }

    private List<Integer> ids() throws Exception {
        return JsonPath.read(list().andReturn().getResponse().getContentAsString(), "$[*].id");
    }

    private static String at(int check) {
        return "$[?(@.id == " + check + ")]";
    }

    private ResultActions send(int user, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body).with(TestUsers.login(user))
                .with(csrf()));
    }
}
