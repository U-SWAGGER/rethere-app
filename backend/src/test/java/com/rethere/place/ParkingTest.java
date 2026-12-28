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

/** 로그인하지 않고 가까운 주차장을 부른다. 장소와 주차장은 모두 지어낸 바다 위의 값이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class ParkingTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 가까운_순서로_세_곳만_직선거리와_받은_날을_함께_준다() throws Exception {
        int place = at("보임");
        int third = lot(1.004);
        int first = lot(1.001);
        int second = lot(0.997);
        lot(1.005);

        assertThat(parking(place)).extracting(p -> p.get("id")).containsExactly(first, second, third);
        assertThat(parking(place).getFirst()).containsOnlyKeys("id", "name", "address", "latitude", "longitude",
                        "distanceMeters", "receivedOn")
                .containsEntry("distanceMeters", 111).containsEntry("receivedOn", "2026-01-02");
    }

    @Test
    void 일_킬로미터보다_먼_곳은_뺀다() throws Exception {
        int place = at("보임");
        int near = lot(1.00899);
        lot(1.00901);
        // 위도와 경도로는 네모 안이지만 대각선으로는 1km가 넘는다
        jdbc.update("UPDATE parking_lots SET longitude = 2.008 WHERE id = ?", lot(1.008));

        assertThat(parking(place)).extracting(p -> p.get("id")).containsExactly(near);
    }

    @Test
    void 없어진_곳에서는_아무것도_주지_않는다() throws Exception {
        lot(1.001);
        int gone = at("보임");
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '없어짐', '모름', '모름')",
                gone);

        assertThat(parking(at("없어진 촬영지"))).isEmpty();
        assertThat(parking(gone)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AREA_ONLY", "HIDDEN"})
    void 위치를_공개하지_않는_장소에서는_아무것도_주지_않는다(String visibility) throws Exception {
        lot(1.001);
        int place = at("보임");
        jdbc.update("UPDATE places SET location_visibility = ?, notice = '승인한 안내', latitude = NULL, longitude = NULL"
                + " WHERE id = ?", visibility, place);

        assertThat(parking(place)).isEmpty();
    }

    @Test
    void 좌표가_없으면_비어_있고_숨긴_장소와_없는_번호는_404다() throws Exception {
        assertThat(parking(TestPlaces.place(jdbc, "보임"))).isEmpty();
        for (int id : new int[] {at("숨김"), -1}) {
            mvc.perform(get("/api/places/" + id + "/parking")).andExpect(status().isNotFound());
        }
    }

    private int at(String visibility) {
        int place = TestPlaces.place(jdbc, visibility);
        jdbc.update("UPDATE places SET latitude = 1.0, longitude = 2.0 WHERE id = ?", place);
        return place;
    }

    private int lot(double latitude) {
        return jdbc.queryForObject("""
                INSERT INTO parking_lots (name, address, latitude, longitude, received_on)
                VALUES ('지어낸 주차장', '지어낸시 가짜로 1', ?, 2.0, '2026-01-02') RETURNING id
                """, Integer.class, latitude);
    }

    private List<Map<String, Object>> parking(int id) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/places/" + id + "/parking")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(), "$.items");
    }
}
