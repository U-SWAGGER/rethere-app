package com.rethere.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 로그인하지 않고 장소 목록을 부른다. 장소와 좌표는 지어낸 값이다. 진짜 장소와 섞이지 않게 지어낸 이름이나 작품으로 찾는다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class PlaceListTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 장소와_작품을_준다() throws Exception {
        int work = work("지어낸 작품", null);
        int place = place(1.5, 1.5);
        film(work, place);
        jdbc.update("UPDATE places SET address = '지어낸시 가짜동' WHERE id = ?", place);
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business, last_checked_on)"
                + " VALUES (?, '있음', '자유', '모름', DATE '2026-05-01')", place);

        assertThat(list("q=지어낸 장소")).singleElement().satisfies(pin -> assertThat(pin)
                .containsOnlyKeys("placeId", "name", "address", "latitude", "longitude", "visitState", "access",
                        "lastCheckedOn", "works", "workCount")
                .containsEntry("placeId", place).containsEntry("workCount", 1).containsEntry("name", "지어낸 장소")
                .containsEntry("address", "지어낸시 가짜동")
                .containsEntry("latitude", 1.5).containsEntry("longitude", 1.5)
                .containsEntry("visitState", "OPEN").containsEntry("access", "자유")
                .containsEntry("lastCheckedOn", "2026-05-01")
                // 조회 수는 없다
                .containsEntry("works", List.of(Map.of("id", work, "title", "지어낸 작품"))));
    }

    @Test
    void 장면에_좌표가_있어도_핀은_장소에_하나만_찍는다() throws Exception {
        int place = place(1.5, 1.5);
        int pond = film(work("연못", null), place);
        scene(pond, 1.1, 1.1);
        scene(pond, 1.9, 1.9);
        scene(film(work("정문", null), place), 1.9, 1.9);
        film(work("모름", null), place);

        assertThat(list("q=지어낸 장소")).extracting(PlaceListTest::spot).containsExactly("1.5 [연못, 정문, 모름]");
    }

    /** 이름과 작품으로는 나온다. 별칭으로는 걸리지 않고, HIDDEN이면 주소와 지역으로도 걸리지 않는다. */
    @ParameterizedTest
    @CsvSource({"AREA_ONLY, true", "HIDDEN, false"})
    void 위치를_공개하지_않는_장소는_좌표가_없고_숨긴_값으로_찾을_수_없다(String locationVisibility, boolean byAddress) throws Exception {
        int place = place(null, null);
        jdbc.update("UPDATE places SET location_visibility = ?, notice = '지어낸 안내', address = '제주특별자치도 없는동'"
                + " WHERE id = ?", locationVisibility, place);
        jdbc.update("INSERT INTO place_aliases (place_id, alias) VALUES (?, '비밀별칭')", place);
        int work = work("지어낸 작품", null);
        scene(film(work, place), 1.5, 1.5);

        assertThat(list("workId=" + work)).singleElement().satisfies(p -> assertThat(p).containsEntry("latitude", null)
                .containsEntry("longitude", null).containsEntry("lastCheckedOn", null)
                .containsEntry("address", byAddress ? "제주특별자치도 없는동" : null));
        assertThat(list("q=비밀별칭")).isEmpty();
        for (String query : List.of("q=없는동", "q=제주", "region=제주")) {
            assertThat(list(query + "&workId=" + work)).hasSize(byAddress ? 1 : 0);
        }
    }

    @Test
    void 이름과_별칭과_주소와_지역과_작품으로_찾는다() throws Exception {
        int place = place(1.5, 1.5);
        jdbc.update("UPDATE places SET name = '가짜 Tower', address = '전라남도 허구시 1' WHERE id = ?", place);
        jdbc.update("INSERT INTO place_aliases (place_id, alias) VALUES (?, '옛 상호')", place);
        int work = work("꾸며낸 이야기", null);
        film(work, place);

        for (String word : List.of("짜tower", "옛상호", "허구 시", "전남", "며낸이야", "전라남도허구")) {
            assertThat(list("workId=" + work + "&q=" + word)).as(word).hasSize(1);
        }
        assertThat(list("workId=" + work + "&region=전남")).hasSize(1);
        // 서로 다른 칸을 이어서 찾지 않는다
        for (String query : List.of("q=Tower전라남도", "q=없는말", "region=전북", "region=전")) {
            assertThat(list("workId=" + work + "&" + query)).as(query).isEmpty();
        }
    }

    @Test
    void 상태로_거르고_상태별_수는_상태를_고르기_전의_수다() throws Exception {
        int work = work("지어낸 작품", null);
        for (String access : new String[] {"자유", "모름", "불가", "통제"}) {
            int place = place(1.5, 1.5);
            jdbc.update("INSERT INTO place_status (place_id, existence, access, business, last_checked_on)"
                    + " VALUES (?, '있음', ?, '모름', DATE '2026-05-01')", place, access);
            film(work, place);
        }
        int gone = place(1.5, 1.5);
        jdbc.update("UPDATE places SET visibility = '없어진 촬영지' WHERE id = ?", gone);
        film(work, gone);

        Map<String, Integer> expected = Map.of("OPEN", 1, "WAITING", 1, "CLOSED", 3);
        for (String state : expected.keySet()) {
            String query = "workId=" + work + "&state=" + state;
            assertThat(list(query)).hasSize(expected.get(state));
            assertThat(this.<Map<String, Integer>>read(query, "$.counts")).isEqualTo(expected);
        }
    }

    @Test
    void 보던_작품의_이름을_주고_숨긴_곳만_있는_작품은_이름도_주지_않는다() throws Exception {
        int shown = work("지어낸 작품", null);
        film(shown, place(1.5, 1.5));
        int secret = work("숨긴 작품", null);
        TestPlaces.appearance(jdbc, secret, place(1.5, 1.5), "숨김");

        assertThat(this.<Map<String, Object>>read("workId=" + shown, "$.work"))
                .isEqualTo(Map.of("id", shown, "title", "지어낸 작품"));
        for (int id : new int[] {secret, -1}) {
            assertThat(this.<Object>read("workId=" + id, "$.work")).isNull();
            assertThat(list("workId=" + id)).isEmpty();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"state=GONE", "state=a", "workId=a",
        "q=123456789012345678901234567890123456789012345678901"})
    void 잘못된_조건은_400이다(String query) throws Exception {
        mvc.perform(get("/api/places?" + query)).andExpect(status().isBadRequest());
    }

    @Test
    void 숨긴_장소와_숨긴_촬영_사실은_없다() throws Exception {
        int work = work("지어낸 작품", null);
        int hidden = place(1.5, 1.5);
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", hidden);
        scene(film(work, hidden), 1.6, 1.6);
        TestPlaces.appearance(jdbc, work, place(1.7, 1.7), "숨김");

        assertThat(list("workId=" + work)).isEmpty();
    }

    @Test
    void 없어진_촬영지와_방문_불가인_곳은_핀이_있다() throws Exception {
        int work = work("지어낸 작품", null);
        int gone = place(1.2, 1.2);
        jdbc.update("UPDATE places SET visibility = '없어진 촬영지' WHERE id = ?", gone);
        film(work, gone);
        int blocked = place(1.4, 1.4);
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '있음', '불가', '모름')",
                blocked);
        film(work, blocked);

        assertThat(list("q=지어낸 장소")).extracting(pin -> pin.get("visitState")).containsExactly("GONE", "BLOCKED");
    }

    @Test
    void 작품은_조회_수_순서로_다섯_편까지이고_보던_작품이_맨_앞이다() throws Exception {
        int place = place(1.5, 1.5);
        film(work("모름1", null), place);
        int last = work("모름2", null);
        film(last, place);
        film(work("10", 10), place);
        film(work("30", 30), place);
        film(work("20-1", 20), place);
        film(work("20-2", 20), place);

        assertThat(list("q=지어낸 장소")).extracting(PlaceListTest::spot).containsExactly("1.5 [30, 20-1, 20-2, 10, 모름1]");
        assertThat(list("workId=" + last)).extracting(PlaceListTest::spot)
                .containsExactly("1.5 [모름2, 30, 20-1, 20-2, 10]");
        // 이곳에서 찍지 않은 작품을 보냈으면 나오지 않는다
        assertThat(list("workId=" + work("다른 작품", null))).isEmpty();
    }

    private List<Map<String, Object>> list(String query) throws Exception {
        return read(query, "$.items");
    }

    private <T> T read(String query, String path) throws Exception {
        var request = get("/api/places");
        for (String pair : query.split("&")) {
            request.param(pair.split("=")[0], pair.split("=", 2)[1]);
        }
        return JsonPath.read(mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8), path);
    }

    /** "위도 [작품 이름]"으로 줄인다. */
    private static String spot(Map<String, Object> pin) {
        List<String> titles = JsonPath.read(pin, "$.works[*].title");
        return pin.get("latitude") + " [" + String.join(", ", titles) + "]";
    }

    private int work(String title, Integer yearlyViews) {
        int work = TestPlaces.work(jdbc, title, null);
        jdbc.update("UPDATE works SET yearly_views = ? WHERE id = ?", yearlyViews, work);
        return work;
    }

    private int place(Double latitude, Double longitude) {
        int place = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET latitude = ?, longitude = ? WHERE id = ?", latitude, longitude, place);
        return place;
    }

    private int film(int work, int place) {
        return TestPlaces.appearance(jdbc, work, place, "보임");
    }

    private void scene(int appearance, Double latitude, Double longitude) {
        jdbc.update("INSERT INTO scenes (appearance_id, description, latitude, longitude) VALUES (?, '지어낸 장면', ?, ?)",
                appearance, latitude, longitude);
    }
}
