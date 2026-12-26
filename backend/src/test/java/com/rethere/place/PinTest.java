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

/** 로그인하지 않고 핀을 부른다. 장소와 좌표는 지어낸 값이고, 진짜 장소와 겹치지 않게 바다 한가운데의 범위를 쓴다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class PinTest {

    private static final String BOX = "south=1&west=1&north=2&east=2";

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

        assertThat(pins(BOX)).singleElement().satisfies(pin -> assertThat(pin)
                .containsOnlyKeys("placeId", "name", "address", "latitude", "longitude", "visitState", "access",
                        "lastCheckedOn", "works")
                .containsEntry("placeId", place).containsEntry("name", "지어낸 장소")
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

        assertThat(pins(BOX)).extracting(PinTest::spot).containsExactly("1.5 [연못, 정문, 모름]");
    }

    @Test
    void 장면이_아니라_장소의_좌표로_범위를_거른다() throws Exception {
        scene(film(work("장소가 밖", null), place(5.0, 5.0)), 1.2, 1.2);
        scene(film(work("장소가 안", null), place(1.5, 1.5)), 5.0, 5.0);
        scene(film(work("장소 좌표 없음", null), TestPlaces.place(jdbc, "보임")), 1.3, 1.3);

        assertThat(pins(BOX)).extracting(PinTest::spot).containsExactly("1.5 [장소가 안]");
    }

    @ParameterizedTest
    @CsvSource({"AREA_ONLY", "HIDDEN"})
    void 위치를_공개하지_않는_장소는_장면에_좌표가_있어도_핀이_없다(String locationVisibility) throws Exception {
        int place = place(null, null);
        jdbc.update("UPDATE places SET location_visibility = ?, notice = '지어낸 안내' WHERE id = ?",
                locationVisibility, place);
        scene(film(work("지어낸 작품", null), place), 1.5, 1.5);

        assertThat(pins(BOX)).isEmpty();
    }

    @Test
    void 숨긴_장소와_숨긴_촬영_사실은_없다() throws Exception {
        int work = work("지어낸 작품", null);
        int hidden = place(1.5, 1.5);
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", hidden);
        scene(film(work, hidden), 1.6, 1.6);
        TestPlaces.appearance(jdbc, work, place(1.7, 1.7), "숨김");

        assertThat(pins(BOX + "&workId=" + work)).isEmpty();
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

        assertThat(pins(BOX)).extracting(pin -> pin.get("visitState")).containsExactly("GONE", "BLOCKED");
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

        assertThat(pins(BOX)).extracting(PinTest::spot).containsExactly("1.5 [30, 20-1, 20-2, 10, 모름1]");
        assertThat(pins(BOX + "&workId=" + last)).extracting(PinTest::spot)
                .containsExactly("1.5 [모름2, 30, 20-1, 20-2, 10]");
        // 이곳에서 찍지 않은 작품을 보냈으면 그대로다
        assertThat(pins(BOX + "&workId=" + work("다른 작품", null))).extracting(PinTest::spot)
                .containsExactly("1.5 [30, 20-1, 20-2, 10, 모름1]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "south=1&west=1&north=2", "south=2&west=1&north=1&east=2", "south=1&west=2&north=2&east=1",
        "south=-91&west=1&north=2&east=2", "south=1&west=1&north=2&east=181", "south=NaN&west=1&north=2&east=2",
        "south=a&west=1&north=2&east=2", BOX + "&workId=a"})
    void 범위가_없거나_잘못되면_400이다(String query) throws Exception {
        mvc.perform(get("/api/map/pins?" + query)).andExpect(status().isBadRequest());
    }

    private List<Map<String, Object>> pins(String query) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/map/pins?" + query)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8), "$.items");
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
