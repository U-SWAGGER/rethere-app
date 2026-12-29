package com.rethere.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import java.nio.charset.StandardCharsets;
import java.util.List;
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

/** 신고와 고치기 요청 처리하기. 장소와 작품은 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class AdminReportTest {

    private static final String DELETE = "{\"accept\":true,\"notVisited\":false}";
    private static final String DELETE_FAKE = "{\"accept\":true,\"notVisited\":true}";
    private static final String KEEP = "{\"accept\":false}";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int admin;
    int writer;
    int reporter;
    int place;
    int work;

    @BeforeEach
    void 장소와_사람() {
        admin = TestUsers.admin(jdbc);
        writer = TestUsers.member(jdbc);
        reporter = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = '몰래 신고한 사람' WHERE id = ?", reporter);
        place = TestPlaces.place(jdbc, "보임");
        work = TestPlaces.work(jdbc, "지어낸 작품", null);
        TestPlaces.appearance(jdbc, work, place, "보임");
    }

    @Test
    void 관리자만_보고_처리한다() throws Exception {
        int id = report(reporter, review("2026-05-01"), "AD");

        mvc.perform(get("/api/admin/reports")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/reports").with(TestUsers.login(writer))).andExpect(status().isForbidden());
        send(writer, post("/api/admin/reports/" + id + "/resolve"), KEEP).andExpect(status().isForbidden());
        assertThat(state(id)).isEqualTo("WAITING");
    }

    @Test
    void 대기_중인_신고와_요청이_먼저_들어온_것부터_나오고_보낸_사람은_나오지_않는다() throws Exception {
        int review = review("2026-05-01");
        int first = report(reporter, review, "AD");
        int second = request("GONE", "지어낸 설명");

        assertThat(ids()).containsExactly(first, second);
        list().andExpect(jsonPath(at(first) + ".reviewId").value(review))
                .andExpect(jsonPath(at(first) + ".reason").value("AD"))
                .andExpect(jsonPath(at(first) + ".nickname").value("지어낸 회원"))
                .andExpect(jsonPath(at(first) + ".userId").value(writer))
                .andExpect(jsonPath(at(first) + ".content").value("지어낸 글"))
                .andExpect(jsonPath(at(first) + ".placeName").value("지어낸 장소"))
                .andExpect(jsonPath(at(second) + ".reviewId").value((Object) null))
                .andExpect(jsonPath(at(second) + ".note").value("지어낸 설명"))
                .andExpect(jsonPath(at(second) + ".placeId").value(place))
                .andExpect(jsonPath(at(second) + ".open").value(true));
        assertThat(list().andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("몰래 신고한 사람");
    }

    @Test
    void 다른_이유로_지우면_리뷰만_사라지고_확인_기록과_확인일은_남는다() throws Exception {
        int review = review("2026-05-01");

        resolve(report(reporter, review, "FACE"), DELETE).andExpect(status().isNoContent());

        assertThat(ids()).isEmpty();
        mvc.perform(get("/api/places/" + place + "/reviews")).andExpect(jsonPath("$.total").value(0));
        send(writer, get("/api/me/reviews"), "").andExpect(jsonPath("$.length()").value(0));
        assertThat(checks(review)).isEqualTo(1);
        assertThat(lastChecked()).isEqualTo("2026-05-01");
        assertThat(jdbc.queryForObject("SELECT user_id FROM change_logs WHERE table_name = 'reviews' AND row_id = ?",
                Integer.class, review)).isEqualTo(admin);
    }

    @Test
    void 가지_않고_쓴_리뷰라서_지우면_확인_기록도_빼고_확인일을_다시_계산한다() throws Exception {
        review("2026-04-01");
        int fake = review("2026-05-01");
        assertThat(lastChecked()).isEqualTo("2026-05-01");

        resolve(report(reporter, fake, "NOT_VISITED"), DELETE_FAKE).andExpect(status().isNoContent());

        assertThat(checks(fake)).isZero();
        assertThat(lastChecked()).isEqualTo("2026-04-01");
    }

    @Test
    void 지우면_같은_리뷰의_신고가_모두_끝나고_다른_리뷰의_신고는_남는다() throws Exception {
        int review = review("2026-05-01");
        int one = report(reporter, review, "AD");
        int two = report(TestUsers.member(jdbc), review, "FACE");
        int other = report(reporter, review("2026-05-02"), "AD");

        resolve(one, DELETE).andExpect(status().isNoContent());

        assertThat(state(two)).isEqualTo("ACCEPTED");
        assertThat(ids()).containsExactly(other);
        resolve(two, DELETE).andExpect(status().isConflict());
    }

    @Test
    void 그대로_두면_그_신고만_닫히고_리뷰는_그대로다() throws Exception {
        int review = review("2026-05-01");
        int one = report(reporter, review, "AD");
        int two = report(TestUsers.member(jdbc), review, "FACE");

        resolve(one, KEEP).andExpect(status().isNoContent());

        assertThat(state(one)).isEqualTo("REJECTED");
        assertThat(ids()).containsExactly(two);
        mvc.perform(get("/api/places/" + place + "/reviews")).andExpect(jsonPath("$.total").value(1));
        resolve(one, DELETE).andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void 고치기_요청은_닫기만_하고_장소를_바꾸지_않는다(boolean accept) throws Exception {
        int id = request("GONE", null);
        var before = jdbc.queryForMap("SELECT * FROM places WHERE id = ?", place);

        resolve(id, "{\"accept\":" + accept + "}").andExpect(status().isNoContent());

        assertThat(state(id)).isEqualTo(accept ? "ACCEPTED" : "REJECTED");
        assertThat(ids()).isEmpty();
        assertThat(jdbc.queryForMap("SELECT * FROM places WHERE id = ?", place)).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_status WHERE place_id = ? AND existence = '없어짐'",
                Integer.class, place)).isZero();
    }

    @Test
    void 쓴_사람이_스스로_지운_리뷰의_신고는_빠지고_409다() throws Exception {
        int review = review("2026-05-01");
        int id = report(reporter, review, "AD");
        send(writer, delete("/api/reviews/" + review), "").andExpect(status().isNoContent());

        assertThat(ids()).isEmpty();
        resolve(id, DELETE_FAKE).andExpect(status().isConflict());
        assertThat(checks(review)).isEqualTo(1);
    }

    @Test
    void 숨긴_장소의_것도_나오지만_장소_화면은_열리지_않는다고_알린다() throws Exception {
        int id = request("GONE", null);
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);

        list().andExpect(jsonPath(at(id) + ".open").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"accept\":true}", "{\"accept\":1}", "{\"accept\":\"true\",\"notVisited\":true}",
        "{\"accept\":true,\"notVisited\":null}", "{\"accept\":false,\"notVisited\":true}", "[]"})
    void 잘못된_값은_400이다(String body) throws Exception {
        int id = report(reporter, review("2026-05-01"), "AD");
        resolve(id, body).andExpect(status().isBadRequest());
        assertThat(state(id)).isEqualTo("WAITING");
    }

    @Test
    void 고치기_요청에_리뷰를_지우라고_보내면_400이고_없는_번호는_404다() throws Exception {
        resolve(request("GONE", null), DELETE_FAKE).andExpect(status().isBadRequest());
        resolve(-1, KEEP).andExpect(status().isNotFound());
    }

    private int review(String date) throws Exception {
        return JsonPath.read(send(writer, post("/api/reviews"), """
                {"placeId":%d,"visitedOn":"%s","rating":4,"status":"SAME","workIds":[%d],"content":"지어낸 글"}
                """.formatted(place, date, work)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(), "$.id");
    }

    private int report(int user, int review, String reason) throws Exception {
        return sent(user, "{\"reviewId\":%d,\"reason\":\"%s\"}".formatted(review, reason));
    }

    private int request(String reason, String note) throws Exception {
        return sent(reporter, "{\"placeId\":%d,\"reason\":\"%s\",\"note\":%s}".formatted(place, reason,
                note == null ? "null" : "\"" + note + "\""));
    }

    private int sent(int user, String body) throws Exception {
        send(user, post("/api/reports"), body).andExpect(status().isNoContent());
        return jdbc.queryForObject("SELECT max(id) FROM reports", Integer.class);
    }

    private String state(int id) {
        return jdbc.queryForObject("SELECT status FROM reports WHERE id = ?", String.class, id);
    }

    private int checks(int review) {
        return jdbc.queryForObject("SELECT count(*) FROM status_checks WHERE review_id = ?", Integer.class, review);
    }

    private String lastChecked() {
        return jdbc.queryForObject("SELECT last_checked_on::text FROM place_status WHERE place_id = ?", String.class, place);
    }

    private ResultActions resolve(int id, String body) throws Exception {
        return send(admin, post("/api/admin/reports/" + id + "/resolve"), body);
    }

    private ResultActions list() throws Exception {
        return send(admin, get("/api/admin/reports"), "").andExpect(status().isOk());
    }

    private List<Integer> ids() throws Exception {
        return JsonPath.read(list().andReturn().getResponse().getContentAsString(), "$[*].id");
    }

    private static String at(int id) {
        return "$[?(@.id == " + id + ")]";
    }

    private ResultActions send(int user, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body).with(TestUsers.login(user))
                .with(csrf()));
    }
}
