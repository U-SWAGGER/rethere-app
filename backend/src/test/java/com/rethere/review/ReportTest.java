package com.rethere.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.TestPlaces;
import com.rethere.review.domain.model.Report;
import com.rethere.trash.TrashCleaner;
import com.rethere.user.TestUsers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 리뷰 신고와 고치기 요청. 동시에 보내는 것과 외래 키를 진짜로 보려고 시험마다 되돌리지 않는다. 장소와 리뷰는 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ReportTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TrashCleaner cleaner;

    int me;
    int writer;
    int place;
    int review;

    @BeforeEach
    void 다른_사람이_쓴_리뷰() {
        me = TestUsers.member(jdbc);
        writer = TestUsers.member(jdbc);
        place = TestPlaces.place(jdbc, "보임");
        review = review(writer);
    }

    @Test
    void 신고와_요청은_대기로_쌓이고_리뷰와_장소는_바뀌지_않는다() throws Exception {
        var before = jdbc.queryForList("SELECT p.*, r.* FROM places p JOIN reviews r ON r.place_id = p.id WHERE p.id = ?", place);

        send(204, onReview("NOT_VISITED"));
        send(204, onPlace("GONE", "\"  지어낸 글\\n둘째 줄 \""));
        send(204, onPlace("WRONG_WORK", "\" \""));

        assertThat(mine()).hasSize(3).allSatisfy(r -> assertThat(r).containsEntry("status", "WAITING"));
        assertThat(mine().get(0)).containsEntry("review_id", review).containsEntry("place_id", null)
                .containsEntry("reason", "NOT_VISITED");
        assertThat(mine().get(1)).containsEntry("place_id", place).containsEntry("note", "지어낸 글\n둘째 줄");
        assertThat(mine().get(2)).containsEntry("note", null);
        assertThat(jdbc.queryForList("SELECT p.*, r.* FROM places p JOIN reviews r ON r.place_id = p.id WHERE p.id = ?", place))
                .isEqualTo(before);
        assertThat(jdbc.queryForList("SELECT 1 FROM status_checks WHERE place_id = ?", place)).isEmpty();
    }

    @Test
    void 가입한_사람만_보낸다() throws Exception {
        var request = post("/api/reports").contentType(MediaType.APPLICATION_JSON).content(onReview("AD"));
        mvc.perform(request.with(csrf())).andExpect(status().isUnauthorized());
        int notJoined = TestUsers.notJoined(jdbc);
        assertThat(answer(notJoined, onReview("AD"))).isEqualTo(403);
        mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON).content(onReview("AD"))
                .with(TestUsers.login(me))).andExpect(status().isForbidden());
    }

    @Test
    void 같은_리뷰를_또_신고해도_한_건이고_다른_사람의_신고는_따로다() throws Exception {
        send(204, onReview("AD"));
        send(204, onReview("FACE"));
        assertThat(mine()).hasSize(1).first().satisfies(r -> assertThat(r).containsEntry("reason", "AD"));

        assertThat(answer(TestUsers.member(jdbc), onReview("AD"))).isEqualTo(204);
        assertThat(count("reports WHERE review_id = ?", review)).isEqualTo(2);
    }

    @Test
    void 동시에_보내도_같은_신고는_한_건이고_하루_수를_넘지_않는다() throws Exception {
        assertThat(together(8, onReview("AD"))).containsOnly(204);
        assertThat(mine()).hasSize(1);

        List<Integer> answers = together(Report.DAILY_MAX + 5, onPlace("GONE", "null"));
        assertThat(answers).containsOnly(204, 429);
        assertThat(mine()).hasSize(Report.DAILY_MAX);
        // 이미 신고한 것은 새로 보내는 것이 아니다
        send(204, onReview("AD"));
        send(429, "{\"reviewId\":%d,\"reason\":\"AD\"}".formatted(review(writer)));

        jdbc.update("UPDATE reports SET created_at = now() - interval '24 hours' WHERE user_id = ?", me);
        send(204, onPlace("GONE", "null"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"reviewId\":R}", "{\"reviewId\":R,\"reason\":null}", "{\"reviewId\":R,\"reason\":\"GONE\"}",
        "{\"placeId\":P,\"reason\":\"AD\"}", "{\"placeId\":P}", "{\"reviewId\":R,\"placeId\":P,\"reason\":\"AD\"}",
        "{\"reviewId\":\"R\",\"reason\":\"AD\"}", "{\"reviewId\":R,\"reason\":\"AD\",\"note\":\"글\"}",
        "{\"placeId\":P,\"reason\":\"GONE\",\"note\":1}", "{\"placeId\":P,\"reason\":\"GONE\",\"note\":\"LONG\"}"})
    void 잘못된_값은_400이다(String body) throws Exception {
        send(400, body.replace("LONG", "가".repeat(201)).replace("R", "" + review).replace("P", "" + place));
        assertThat(mine()).isEmpty();
    }

    @Test
    void 내가_쓴_리뷰는_신고할_수_없고_목록에서_내_것인지_알려준다() throws Exception {
        assertThat(answer(writer, onReview("AD"))).isEqualTo(400);

        String url = "/api/places/" + place + "/reviews";
        mvc.perform(get(url).with(TestUsers.login(writer))).andExpect(jsonPath("$.items[0].mine").value(true));
        mvc.perform(get(url).with(TestUsers.login(me))).andExpect(jsonPath("$.items[0].mine").value(false));
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].mine").value(false));
    }

    @Test
    void 볼_수_없는_리뷰와_장소는_404다() throws Exception {
        send(404, "{\"reviewId\":-1,\"reason\":\"AD\"}");
        send(404, "{\"placeId\":-1,\"reason\":\"GONE\"}");
        jdbc.update("UPDATE reviews SET deleted_at = now() WHERE id = ?", review);
        send(404, onReview("AD"));
        jdbc.update("UPDATE reviews SET deleted_at = NULL WHERE id = ?", review);
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);
        send(404, onReview("AD"));
        send(404, onPlace("GONE", "null"));
        assertThat(mine()).isEmpty();
    }

    @Test
    void 위치를_공개하지_않는_곳은_받지_않는다() throws Exception {
        jdbc.update("UPDATE places SET location_visibility = 'AREA_ONLY', notice = '지어낸 안내' WHERE id = ?", place);
        send(404, onReview("AD"));
        send(409, onPlace("GONE", "\"지어낸 글\""));
        assertThat(mine()).isEmpty();
    }

    @Test
    void 보낸_사람이_탈퇴하면_이유만_남는다() throws Exception {
        send(204, onReview("AD"));
        send(204, onPlace("GONE", "\"지어낸 글\""));

        withdraw(me);

        assertThat(jdbc.queryForMap("SELECT user_id, reason, note, status FROM reports WHERE place_id = ?", place))
                .containsEntry("user_id", null).containsEntry("reason", "GONE").containsEntry("note", null)
                .containsEntry("status", "WAITING");
        assertThat(count("reports WHERE review_id = ? AND user_id IS NULL", review)).isOne();
    }

    @Test
    void 신고된_리뷰를_쓴_사람도_탈퇴할_수_있고_신고도_지워진다() throws Exception {
        send(204, onReview("AD"));
        withdraw(writer);
        assertThat(mine()).isEmpty();
    }

    @Test
    void 신고된_리뷰도_30일_뒤에_완전히_지워진다() throws Exception {
        send(204, onReview("AD"));
        jdbc.update("UPDATE reviews SET deleted_at = now() - interval '30 days' WHERE id = ?", review);
        cleaner.clean();
        assertThat(count("reviews WHERE id = ?", review)).isZero();
        assertThat(mine()).isEmpty();
    }

    private int review(int user) {
        return jdbc.queryForObject("INSERT INTO reviews (user_id, place_id, visited_on, rating, no_work)"
                + " VALUES (?, ?, '2026-05-01', 4, true) RETURNING id", Integer.class, user, place);
    }

    private String onReview(String reason) {
        return "{\"reviewId\":%d,\"reason\":\"%s\"}".formatted(review, reason);
    }

    private String onPlace(String reason, String note) {
        return "{\"placeId\":%d,\"reason\":\"%s\",\"note\":%s}".formatted(place, reason, note);
    }

    private void send(int expected, String body) throws Exception {
        assertThat(answer(me, body)).isEqualTo(expected);
    }

    private int answer(int user, String body) throws Exception {
        return mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON).content(body)
                .with(TestUsers.login(user)).with(csrf())).andReturn().getResponse().getStatus();
    }

    private List<Integer> together(int times, String body) throws Exception {
        try (var pool = Executors.newFixedThreadPool(times)) {
            List<Callable<Integer>> calls = Collections.nCopies(times, () -> answer(me, body));
            List<Integer> answers = new ArrayList<>();
            for (Future<Integer> answer : pool.invokeAll(calls)) {
                answers.add(answer.get());
            }
            return answers;
        }
    }

    private void withdraw(int user) throws Exception {
        mvc.perform(delete("/api/me").with(TestUsers.login(user)).with(csrf())).andExpect(status().isNoContent());
    }

    private List<Map<String, Object>> mine() {
        return jdbc.queryForList("SELECT * FROM reports WHERE user_id = ? ORDER BY id", me);
    }

    private int count(String from, Object... args) {
        return jdbc.queryForObject("SELECT count(*) FROM " + from, Integer.class, args);
    }
}
