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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
    void 이름과_종류를_함께_걸고_띄어쓰기와_대소문자를_보지_않는다() throws Exception {
        int drama = shown("지어낸 Abc 이야기", null);
        int movie = shown("지어낸Abc 영화판", null);
        jdbc.update("UPDATE works SET type = '영화' WHERE id = ?", movie);
        shown("다른 작품", null);

        assertThat(found("q=어낸 aBC")).containsExactlyInAnyOrder(drama, movie);
        assertThat(found("q=어낸abc&type=영화")).containsExactly(movie);
        assertThat(found("q=어낸abc이야기&type=영화")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"100%", "_", "'", "\\"})
    void 이름의_기호도_글자_그대로_찾는다(String mark) throws Exception {
        int id = shown("지어낸기호" + mark + "작품", null);
        shown("지어낸기호 없는 작품", null);

        assertThat(found("q=지어낸기호" + mark)).containsExactly(id);
    }

    @ParameterizedTest
    @CsvSource({"2020, 2020-01-01", "2010, 2019-12-31", "2010, 2010-01-01", "2000, 2009-12-31", "1990, 1999-12-31",
        "1990, 1961-05-01"})
    void 시기의_처음과_끝_날을_넣고_공개일을_모르는_작품은_뺀다(int decade, LocalDate releasedOn) throws Exception {
        int id = shown("지어낸시기 작품", releasedOn);
        shown("지어낸시기 모르는 작품", null);

        for (int each : List.of(1990, 2000, 2010, 2020)) {
            assertThat(found("q=지어낸시기&decade=" + each)).isEqualTo(each == decade ? List.of(id) : List.of());
        }
    }

    @Test
    void 네_가지로_정렬하고_공개일을_모르면_맨_뒤다() throws Exception {
        int old = shown("지어낸순서 다", LocalDate.of(1999, 1, 1));
        int unknown = shown("지어낸순서 가", null);
        int recent = shown("지어낸순서 나", LocalDate.of(2020, 1, 1));
        film(recent, "보임", "보임");

        assertThat(found("q=지어낸순서")).containsExactly(recent, unknown, old);
        assertThat(found("q=지어낸순서&sort=new")).containsExactly(recent, old, unknown);
        assertThat(found("q=지어낸순서&sort=old")).containsExactly(old, recent, unknown);
        assertThat(found("q=지어낸순서&sort=title")).containsExactly(unknown, recent, old);
    }

    @Test
    void 열_편씩_나누고_수를_준다() throws Exception {
        List<Integer> ids = new ArrayList<>();
        for (int i = 10; i < 21; i++) {
            ids.add(shown("지어낸쪽 " + i, null));
        }
        // 촬영지가 여럿이어도 작품은 한 번만 센다
        film(ids.get(10), "보임", "보임");
        film(TestPlaces.work(jdbc, "지어낸쪽 숨김", null), "숨김", "보임");

        assertThat(read("q=지어낸쪽&sort=title", "$.total")).isEqualTo(List.of(11));
        assertThat(read("q=지어낸쪽&sort=title", "$.pages")).isEqualTo(List.of(2));
        assertThat(read("q=지어낸쪽&sort=title", "$.items[*].id")).isEqualTo(ids.subList(0, 10));
        assertThat(read("q=지어낸쪽&sort=title&page=2", "$.items[*].id")).isEqualTo(ids.subList(10, 11));
        assertThat(read("q=지어낸쪽&page=3", "$.items[*].id")).isEmpty();
        assertThat(read("q=지어낸쪽&page=3", "$.total")).isEqualTo(List.of(11));
    }

    @Test
    void 숨긴_곳만_있는_작품은_이름을_정확히_넣어도_없고_수에도_들어가지_않는다() throws Exception {
        film(TestPlaces.work(jdbc, "지어낸숨김 작품", null), "숨김", "보임");

        assertThat(found("q=지어낸숨김 작품")).isEmpty();
        assertThat(read("q=지어낸숨김 작품", "$.total")).isEqualTo(List.of(0));
    }

    @Test
    void 제어_문자가_있어도_오류가_나지_않는다() throws Exception {
        assertThat(found("q=없는\u0000이름")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"type=예능", "decade=1980", "decade=a", "sort=views", "page=0", "page=-1", "page=10000"})
    void 잘못된_조건은_400이다(String query) throws Exception {
        mvc.perform(get("/api/works?" + query)).andExpect(status().isBadRequest());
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

    /** 보여줄 촬영지가 한 곳 있는 작품. */
    private int shown(String title, LocalDate releasedOn) {
        int id = TestPlaces.work(jdbc, title, releasedOn);
        film(id, "보임", "보임");
        return id;
    }

    private List<Object> found(String query) throws Exception {
        return read(query, "$.items[*].id");
    }

    /** "이름=값&이름=값"으로 부르고 응답에서 고른다. 값 하나도 목록으로 준다. */
    private List<Object> read(String query, String path) throws Exception {
        var request = get("/api/works");
        for (String pair : query.split("&")) {
            request.param(pair.split("=")[0], pair.split("=", 2)[1]);
        }
        Object value = JsonPath.read(mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(), path);
        return value instanceof List<?> list ? List.copyOf(list) : List.of(value);
    }

    /** 응답에서 이 번호의 작품만 나온 순서대로 고른다. */
    private List<Map<String, Object>> items(Integer... ids) throws Exception {
        List<Map<String, Object>> all = new ArrayList<>();
        int page = 1;
        int pages;
        do {
            String body = mvc.perform(get("/api/works?page=" + page)).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString();
            all.addAll(JsonPath.<List<Map<String, Object>>>read(body, "$.items"));
            pages = JsonPath.read(body, "$.pages");
        } while (page++ < pages);
        return all.stream().filter(w -> List.of(ids).contains(w.get("id"))).toList();
    }
}
