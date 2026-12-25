package com.rethere.work;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 로그인하지 않고 작품 목록을 부른다. DB에 다른 작품이 있어도 되게, 시험이 넣은 작품만 골라서 본다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class WorkListTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 약속한_값만_준다() throws Exception {
        int id = TestPlaces.work(jdbc, "지어낸 작품", LocalDate.of(2016, 12, 2));
        film(id, "보임", "보임");

        assertThat(items(id)).containsExactly(
                Map.of("id", id, "title", "지어낸 작품", "type", "드라마", "year", 2016, "placeCount", 1));
    }

    @Test
    void 촬영지_수는_장소와_촬영_사실이_모두_숨김이_아닌_것만_센다() throws Exception {
        int id = TestPlaces.work(jdbc, "지어낸 작품", null);
        film(id, "보임", "보임");
        film(id, "없어진 촬영지", "보임");
        film(id, "숨김", "보임");
        film(id, "보임", "숨김");
        film(id, "숨김", "숨김");
        // 승인한 안내가 없는 비공개 장소는 상세에서 404이므로 여기서도 세지 않는다
        int noNotice = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET location_visibility = 'AREA_ONLY' WHERE id = ?", noNotice);
        TestPlaces.appearance(jdbc, id, noNotice, "보임");

        assertThat(items(id)).singleElement().satisfies(w -> assertThat(w).containsEntry("placeCount", 2));
    }

    @Test
    void 보여줄_촬영지가_없는_작품은_목록에_없다() throws Exception {
        int onlyHidden = TestPlaces.work(jdbc, "숨긴 곳만 있는 작품", null);
        film(onlyHidden, "숨김", "보임");
        film(onlyHidden, "보임", "숨김");
        int noPlace = TestPlaces.work(jdbc, "촬영지가 없는 작품", null);

        assertThat(items(onlyHidden, noPlace)).isEmpty();
    }

    @Test
    void 연도를_모르면_null이다() throws Exception {
        int id = TestPlaces.work(jdbc, "지어낸 작품", null);
        film(id, "보임", "보임");

        assertThat(items(id)).singleElement().satisfies(w -> assertThat(w).containsEntry("year", null));
    }

    @Test
    void 촬영지가_많은_순서이고_같으면_이름_순서다() throws Exception {
        int second = TestPlaces.work(jdbc, "나 작품", null);
        film(second, "보임", "보임");
        int first = TestPlaces.work(jdbc, "가 작품", null);
        film(first, "보임", "보임");
        int most = TestPlaces.work(jdbc, "다 작품", null);
        film(most, "보임", "보임");
        film(most, "보임", "보임");

        assertThat(items(first, second, most)).extracting(w -> w.get("id")).containsExactly(most, first, second);
    }

    @Test
    void 오류는_ProblemDetail_모양이다() throws Exception {
        mvc.perform(get("/api/none").with(TestUsers.login(TestUsers.member(jdbc))))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    private void film(int workId, String placeVisibility, String appearanceVisibility) {
        TestPlaces.appearance(jdbc, workId, TestPlaces.place(jdbc, placeVisibility), appearanceVisibility);
    }

    /** 응답에서 이 번호의 작품만 나온 순서대로 고른다. */
    private List<Map<String, Object>> items(Integer... ids) throws Exception {
        String body = mvc.perform(get("/api/works")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        List<Map<String, Object>> all = JsonPath.read(body, "$.items");
        return all.stream().filter(w -> List.of(ids).contains(w.get("id"))).toList();
    }
}
