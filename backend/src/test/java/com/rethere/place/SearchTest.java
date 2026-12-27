package com.rethere.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 로그인하지 않고 찾는다. 작품, 장소, 별칭, 주소는 지어낸 값이다. 초기 데이터와 섞이지 않게 지어낸 말로 찾는다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class SearchTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 옛_이름으로_찾아도_지금_이름의_장소와_그곳에서_찍은_작품이_나온다() throws Exception {
        int place = place("꾸며낸 다방", "보임");
        jdbc.update("UPDATE places SET address = '허구도 상상군 1' WHERE id = ?", place);
        jdbc.update("INSERT INTO place_aliases (place_id, alias) VALUES (?, '허구 옛다방')", place);
        int work = TestPlaces.work(jdbc, "허구의 계절", java.time.LocalDate.of(2016, 12, 2));
        film(work, place);

        Map<String, Object> found = search("허구옛 다방");
        assertThat(places(found)).singleElement().satisfies(p -> assertThat(p)
                .containsOnlyKeys("placeId", "name", "address", "visitState", "access", "lastCheckedOn", "works")
                .containsEntry("placeId", place).containsEntry("name", "꾸며낸 다방")
                .containsEntry("address", "허구도 상상군 1").containsEntry("visitState", "WAITING")
                .containsEntry("works", List.of(Map.of("id", work, "title", "허구의 계절"))));
        assertThat(works(found)).singleElement().isEqualTo(
                Map.of("id", work, "title", "허구의 계절", "type", "드라마", "year", 2016, "placeCount", 1));
    }

    @Test
    void 작품_이름으로_찾으면_그_작품의_장소도_나오고_장소의_작품은_자르지_않는다() throws Exception {
        int place = place("꾸며낸 공원", "보임");
        for (int i = 1; i <= 6; i++) {
            film(work("가공 드라마 " + i, 100 - i), place);
        }

        Map<String, Object> found = search("가공드라마3");
        assertThat(titles(works(found))).containsExactly("가공 드라마 3");
        assertThat(names(places(found))).containsExactly("꾸며낸 공원");
        // 찾은 작품이 맨 앞이고, 나머지는 많이 찾는 작품부터다
        assertThat(titles(JsonPath.read(found, "$.places[0].works"))).containsExactly(
                "가공 드라마 3", "가공 드라마 1", "가공 드라마 2", "가공 드라마 4", "가공 드라마 5", "가공 드라마 6");
    }

    @Test
    void 지역으로_찾으면_그곳에서_찍은_작품도_나오고_이름이_맞은_작품이_앞이다() throws Exception {
        int here = place("꾸며낸 정자", "보임");
        jdbc.update("UPDATE places SET address = '허구도 상상군 2' WHERE id = ?", here);
        film(work("지어낸 사연", 999), here);
        int there = place("꾸며낸 다리", "보임");
        int titled = work("상상군 이야기", null);
        film(titled, there);
        film(titled, here);

        Map<String, Object> found = search("상상군");
        assertThat(titles(works(found))).containsExactly("상상군 이야기", "지어낸 사연");
        assertThat(JsonPath.<List<Integer>>read(found, "$.works[*].placeCount")).containsExactly(2, 1);
        assertThat(names(places(found))).containsExactlyInAnyOrder("꾸며낸 정자", "꾸며낸 다리");
    }

    @Test
    void 숨긴_장소와_숨긴_촬영_사실은_이름을_정확히_넣어도_나오지_않는다() throws Exception {
        film(work("감춘 작품", null), place("감춘 장소 하나", "숨김"));
        int place = place("꾸며낸 우물", "보임");
        film(work("보이는 작품", null), place);
        TestPlaces.appearance(jdbc, work("감춘 촬영", null), place, "숨김");

        for (String word : List.of("감춘 장소 하나", "감춘 작품", "감춘 촬영")) {
            Map<String, Object> found = search(word);
            assertThat(works(found)).as(word).isEmpty();
            assertThat(places(found)).as(word).isEmpty();
        }
        assertThat(titles(JsonPath.read(search("꾸며낸 우물"), "$.places[0].works"))).containsExactly("보이는 작품");
    }

    /** 이름과 작품으로는 나온다. 별칭으로는 걸리지 않고, HIDDEN이면 주소로도 걸리지 않는다. */
    @ParameterizedTest
    @CsvSource({"AREA_ONLY, true", "HIDDEN, false"})
    void 위치를_공개하지_않는_장소는_별칭으로_찾을_수_없다(String locationVisibility, boolean byAddress) throws Exception {
        int place = place("비밀 하숙", "보임");
        jdbc.update("UPDATE places SET location_visibility = ?, notice = '지어낸 안내', address = '허구도 비밀동'"
                + " WHERE id = ?", locationVisibility, place);
        jdbc.update("INSERT INTO place_aliases (place_id, alias) VALUES (?, '숨은별칭')", place);
        film(work("비밀의 작품", null), place);

        Map<String, Object> byAlias = search("숨은별칭");
        assertThat(places(byAlias)).isEmpty();
        assertThat(works(byAlias)).isEmpty();
        Map<String, Object> byArea = search("비밀동");
        assertThat(places(byArea)).hasSize(byAddress ? 1 : 0);
        assertThat(works(byArea)).hasSize(byAddress ? 1 : 0);
        for (String word : List.of("비밀 하숙", "비밀의 작품")) {
            assertThat(places(search(word))).as(word).singleElement()
                    .satisfies(p -> assertThat(p).containsEntry("address", byAddress ? "허구도 비밀동" : null));
        }
    }

    @Test
    void 빈_말은_빈_목록이고_긴_말은_받지_않는다() throws Exception {
        for (String word : List.of("", "   ")) {
            assertThat(search(word)).isEqualTo(Map.of("works", List.of(), "places", List.of()));
        }
        mvc.perform(get("/api/search").param("q", "가".repeat(51))).andExpect(status().isBadRequest());
    }

    private Map<String, Object> search(String q) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/search").param("q", q)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8), "$");
    }

    private static List<Map<String, Object>> works(Map<String, Object> found) {
        return JsonPath.read(found, "$.works");
    }

    private static List<Map<String, Object>> places(Map<String, Object> found) {
        return JsonPath.read(found, "$.places");
    }

    private static List<String> titles(List<Map<String, Object>> works) {
        return works.stream().map(w -> (String) w.get("title")).toList();
    }

    private static List<String> names(List<Map<String, Object>> places) {
        return places.stream().map(p -> (String) p.get("name")).toList();
    }

    private int work(String title, Integer yearlyViews) {
        int work = TestPlaces.work(jdbc, title, null);
        jdbc.update("UPDATE works SET yearly_views = ? WHERE id = ?", yearlyViews, work);
        return work;
    }

    private int place(String name, String visibility) {
        int place = TestPlaces.place(jdbc, visibility);
        jdbc.update("UPDATE places SET name = ? WHERE id = ?", name, place);
        return place;
    }

    private void film(int work, int place) {
        TestPlaces.appearance(jdbc, work, place, "보임");
    }
}
