package com.rethere.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.SharedDb;
import com.rethere.TestPlaces;
import com.rethere.place.LastChecked;
import com.rethere.review.application.usecase.ReviewQueryUseCase;
import com.rethere.user.TestUsers;
import jakarta.persistence.EntityManager;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 장소와 작품은 모두 지어낸 것이다. */
@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class PlaceReviewTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    @Autowired
    LastChecked lastChecked;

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
    void 그대로예요는_방문한_날이_바로_확인일이_되고_뒤로_가지_않는다() throws Exception {
        assertThat(checkedOn()).isNull();
        write("2026-05-01", "SAME");
        assertThat(checkedOn()).isEqualTo("2026-05-01");
        write("2026-06-01", "SAME");
        write("2026-04-01", "SAME");
        assertThat(checkedOn()).isEqualTo("2026-06-01");
        mvc.perform(get("/api/places/" + place)).andExpect(jsonPath("$.status.lastCheckedOn").value("2026-06-01"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHANGED", "GONE", "WRONG_LOCATION", "OTHER"})
    void 나머지는_관리자가_확인하기_전에는_반영하지_않는다(String answer) throws Exception {
        write("2026-05-01", "SAME");
        int id = write("2026-06-01", answer);
        assertThat(checkedOn()).isEqualTo("2026-05-01");

        jdbc.update("UPDATE status_checks SET applied = true WHERE review_id = ?", id);
        lastChecked.refresh(place);
        assertThat(checkedOn()).isEqualTo("2026-06-01");
    }

    @Test
    void 반영한_기록이_모두_빠지면_확인일이_없어지고_방문_상태는_그대로다() throws Exception {
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '있음', '자유', '모름')", place);
        write("2026-05-01", "SAME");
        jdbc.update("DELETE FROM status_checks WHERE place_id = ?", place);
        lastChecked.refresh(place);
        assertThat(checkedOn()).isNull();
        assertThat(jdbc.queryForObject("SELECT access FROM place_status WHERE place_id = ?", String.class, place))
                .isEqualTo("자유");
    }

    @Test
    void 최근에_방문한_것부터_로그인_없이_본다() throws Exception {
        int old = write("2026-04-01", "SAME");
        int recent = write("2026-06-01", "OTHER");
        int later = write("2026-04-01", "SAME");
        jdbc.update("INSERT INTO review_tags VALUES (?, 'GOOD_PHOTOS'), (?, 'EASY_PARKING')", recent, recent);

        list().andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.items[*].id", contains(recent, later, old)))
                .andExpect(jsonPath("$.items[0].nickname").value("지어낸 회원"))
                .andExpect(jsonPath("$.items[0].visitedOn").value("2026-06-01"))
                .andExpect(jsonPath("$.items[0].rating").value(4)).andExpect(jsonPath("$.items[0].status").value("OTHER"))
                .andExpect(jsonPath("$.items[0].works", contains("지어낸 작품")))
                .andExpect(jsonPath("$.items[0].tags", contains("EASY_PARKING", "GOOD_PHOTOS")))
                .andExpect(jsonPath("$.items[0].content").value(nullValue()))
                // 기타에 적은 글은 관리자만 본다
                .andExpect(content().string(Matchers.not(Matchers.containsString("관리자에게 적은 글"))));
    }

    @Test
    void 공개되는_리뷰에는_닉네임_태그가_없다() throws Exception {
        jdbc.update("UPDATE users SET tag = 'P4R7TW' WHERE id = ?", me);
        write("2026-04-01", "SAME");

        list().andExpect(jsonPath("$.items[0].nickname").value("지어낸 회원"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("P4R7TW"))));
    }

    @Test
    void 현장_상태는_사람_수로_세고_지운_리뷰는_빼고_센다() throws Exception {
        write("2026-04-01", "SAME");
        write("2026-05-01", "SAME");
        me = TestUsers.member(jdbc);
        write("2026-05-01", "SAME");
        int deleted = write("2026-05-02", "CHANGED");
        jdbc.update("UPDATE reviews SET deleted_at = now() WHERE id = ?", deleted);

        list().andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.answers.SAME").value(2)).andExpect(jsonPath("$.answers.CHANGED").doesNotExist());
    }

    @Test
    void 별점의_평균을_소수_한_자리로_주고_지운_리뷰는_뺀다() throws Exception {
        list().andExpect(jsonPath("$.average").value(nullValue()));
        for (int rating : new int[] {5, 4, 4}) {
            jdbc.update("UPDATE reviews SET rating = ? WHERE id = ?", rating, write("2026-05-01", "SAME"));
        }
        jdbc.update("UPDATE reviews SET rating = 1, deleted_at = now() WHERE id = ?", write("2026-05-01", "SAME"));
        list().andExpect(jsonPath("$.average").value(4.3));
    }

    @Test
    void 열_개씩_나누어_준다() throws Exception {
        for (int i = 0; i < ReviewQueryUseCase.PAGE_SIZE + 1; i++) {
            write("2026-05-01", "SAME");
        }
        list().andExpect(jsonPath("$.items", hasSize(10))).andExpect(jsonPath("$.total").value(11));
        mvc.perform(get("/api/places/" + place + "/reviews?page=2")).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(get("/api/places/" + place + "/reviews?page=0")).andExpect(status().isBadRequest());
    }

    @Test
    void 쓴_뒤에_숨긴_것은_나오지_않는다() throws Exception {
        write("2026-05-01", "SAME");
        jdbc.update("UPDATE appearances SET visibility = '숨김' WHERE place_id = ?", place);
        list().andExpect(jsonPath("$.items[0].works", hasSize(0)));

        change("location_visibility = 'AREA_ONLY', notice = '지어낸 안내'");
        list().andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.answers.SAME").doesNotExist());

        change("visibility = '숨김'");
        mvc.perform(get("/api/places/" + place + "/reviews")).andExpect(status().isNotFound());
        mvc.perform(get("/api/places/-1/reviews")).andExpect(status().isNotFound());
    }

    private void change(String set) {
        jdbc.update("UPDATE places SET " + set + " WHERE id = ?", place);
        // 시험은 한 트랜잭션이라 JPA가 읽어 둔 값이 남는다
        entities.clear();
    }

    private String checkedOn() {
        entities.clear();
        return jdbc.query("SELECT last_checked_on::text FROM place_status WHERE place_id = ?",
                rs -> rs.next() ? rs.getString(1) : null, place);
    }

    private ResultActions list() throws Exception {
        return mvc.perform(get("/api/places/" + place + "/reviews")).andExpect(status().isOk());
    }

    private int write(String visitedOn, String answer) throws Exception {
        String body = "{\"placeId\":%d,\"visitedOn\":\"%s\",\"rating\":4,\"status\":\"%s\",\"statusNote\":%s,\"workIds\":[%d]}"
                .formatted(place, visitedOn, answer, answer.equals("OTHER") ? "\"관리자에게 적은 글\"" : "null", work);
        return JsonPath.read(mvc.perform(post("/api/reviews").with(TestUsers.login(me)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }
}
