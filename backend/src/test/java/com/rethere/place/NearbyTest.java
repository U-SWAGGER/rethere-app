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

/** 로그인하지 않고 가까운 장소를 부른다. 좌표는 모두 지어낸 바다 위의 값이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class NearbyTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 가까운_순서로_세_곳만_거리와_함께_준다() throws Exception {
        int here = at("보임", 1.0);
        int third = at("보임", 1.03);
        int first = at("보임", 1.01);
        int second = at("보임", 0.98);
        at("보임", 1.04);

        assertThat(nearby(here)).extracting(p -> p.get("id")).containsExactly(first, second, third);
        assertThat(nearby(here).getFirst()).containsOnlyKeys("id", "name", "visitState", "access", "distanceMeters")
                .containsEntry("distanceMeters", 1112).containsEntry("visitState", "WAITING")
                .containsEntry("access", "모름");
    }

    @Test
    void 삼십_킬로미터보다_먼_곳은_뺀다() throws Exception {
        int here = at("보임", 1.0);
        int near = at("보임", 1.269);
        at("보임", 1.271);

        assertThat(nearby(here)).extracting(p -> p.get("id")).containsExactly(near);
    }

    @Test
    void 숨긴_곳과_없어진_곳과_위치를_공개하지_않는_곳은_없다() throws Exception {
        int here = at("보임", 1.0);
        at("숨김", 1.01);
        at("없어진 촬영지", 1.01);
        int closed = at("보임", 1.01);
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '없어짐', '모름', '모름')",
                closed);
        for (String visibility : List.of("AREA_ONLY", "HIDDEN")) {
            secret(at("보임", 1.01), visibility);
        }
        // 보여줄 촬영 사실이 없는 곳
        int noWork = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET latitude = 1.01, longitude = 2.0 WHERE id = ?", noWork);
        TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "숨긴 작품", null), noWork, "숨김");

        assertThat(nearby(here)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AREA_ONLY", "HIDDEN"})
    void 위치를_공개하지_않는_장소에서는_아무것도_주지_않는다(String visibility) throws Exception {
        int here = at("보임", 1.0);
        at("보임", 1.01);
        secret(here, visibility);

        assertThat(nearby(here)).isEmpty();
    }

    @Test
    void 좌표가_없으면_비어_있고_숨긴_장소와_없는_번호는_404다() throws Exception {
        assertThat(nearby(TestPlaces.place(jdbc, "보임"))).isEmpty();
        for (int id : new int[] {at("숨김", 1.0), -1}) {
            mvc.perform(get("/api/places/" + id + "/nearby")).andExpect(status().isNotFound());
        }
    }

    private int at(String visibility, double latitude) {
        int place = TestPlaces.place(jdbc, visibility);
        jdbc.update("UPDATE places SET latitude = ?, longitude = 2.0 WHERE id = ?", latitude, place);
        TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품", null), place, "보임");
        return place;
    }

    private void secret(int place, String visibility) {
        jdbc.update("UPDATE places SET location_visibility = ?, notice = '승인한 안내', latitude = NULL, longitude = NULL"
                + " WHERE id = ?", visibility, place);
    }

    private List<Map<String, Object>> nearby(int id) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/places/" + id + "/nearby")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(), "$.items");
    }
}
