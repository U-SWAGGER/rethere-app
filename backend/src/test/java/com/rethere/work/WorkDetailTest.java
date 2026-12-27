package com.rethere.work;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import java.time.LocalDate;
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

/** 로그인하지 않고 작품 하나를 부른다. 작품과 장소는 지어낸 값이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class WorkDetailTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 작품과_장소를_준다() throws Exception {
        int work = TestPlaces.work(jdbc, "지어낸 작품", LocalDate.of(2016, 12, 2));
        int place = checkedPlace(work, "EXACT");
        jdbc.update("UPDATE places SET latitude = 1.5, longitude = 2.5 WHERE id = ?", place);

        Map<String, Object> json = JsonPath.read(body(work), "$");
        assertThat(json).containsOnlyKeys("id", "title", "type", "year", "places")
                .containsEntry("id", work).containsEntry("title", "지어낸 작품").containsEntry("type", "드라마")
                .containsEntry("year", 2016);
        assertThat(places(work)).singleElement().satisfies(p -> assertThat(p)
                .containsOnlyKeys("id", "name", "address", "latitude", "longitude", "visitState", "access",
                        "lastCheckedOn", "locationOpen", "checked", "scenes")
                .containsEntry("latitude", 1.5).containsEntry("longitude", 2.5)
                .containsEntry("id", place).containsEntry("name", "지어낸 장소")
                .containsEntry("address", "지어낸시 가짜동").containsEntry("visitState", "OPEN")
                .containsEntry("access", "자유").containsEntry("lastCheckedOn", "2026-05-01")
                .containsEntry("locationOpen", true).containsEntry("checked", true)
                // 다듬지 않은 장면은 없다
                .containsEntry("scenes", List.of("금지-장면")));
    }

    @ParameterizedTest
    @CsvSource({"AREA_ONLY", "HIDDEN"})
    void 위치를_공개하지_않는_장소는_좌표와_장면과_확인_표시와_확인한_날을_빼고_준다(String locationVisibility) throws Exception {
        int work = TestPlaces.work(jdbc, "지어낸 작품", null);
        checkedPlace(work, locationVisibility);

        assertThat(body(work)).doesNotContain("금지", "2026-05-01");
        assertThat(places(work)).singleElement().satisfies(p -> assertThat(p)
                .containsEntry("address", locationVisibility.equals("HIDDEN") ? null : "지어낸시 가짜동")
                .containsEntry("latitude", null).containsEntry("longitude", null)
                .containsEntry("lastCheckedOn", null).containsEntry("locationOpen", false)
                .containsEntry("checked", false).containsEntry("scenes", List.of()));
    }

    @Test
    void 숨긴_장소와_숨긴_촬영_사실은_없다() throws Exception {
        int work = TestPlaces.work(jdbc, "지어낸 작품", null);
        int shown = TestPlaces.place(jdbc, "보임");
        TestPlaces.appearance(jdbc, work, shown, "보임");
        TestPlaces.appearance(jdbc, work, TestPlaces.place(jdbc, "숨김"), "보임");
        TestPlaces.appearance(jdbc, work, TestPlaces.place(jdbc, "보임"), "숨김");

        assertThat(places(work)).extracting(p -> p.get("id")).containsExactly(shown);
    }

    @Test
    void 숨긴_곳만_있는_작품과_없는_번호는_똑같은_404다() throws Exception {
        int onlyHidden = TestPlaces.work(jdbc, "지어낸 작품", null);
        TestPlaces.appearance(jdbc, onlyHidden, TestPlaces.place(jdbc, "숨김"), "보임");

        assertThat(notFound(onlyHidden)).isEqualTo(notFound(-1));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
        "보임, 있음, 자유, 2026-05-01, OPEN",
        "보임, 있음, 유료·예약, 2026-05-01, OPEN",
        "보임, 있음, 자유, NULL, WAITING",
        "보임, 있음, 모름, 2026-05-01, WAITING",
        "보임, 있음, 불가, 2026-05-01, BLOCKED",
        "보임, 있음, 통제, NULL, BLOCKED",
        "보임, 있음, 사유지, NULL, BLOCKED",
        "보임, 없어짐, 자유, 2026-05-01, GONE",
        "없어진 촬영지, 있음, 자유, 2026-05-01, GONE"})
    void 방문_상태를_나눈다(String visibility, String existence, String access, LocalDate checkedOn, String expected)
            throws Exception {
        int work = TestPlaces.work(jdbc, "지어낸 작품", null);
        int place = TestPlaces.place(jdbc, visibility);
        TestPlaces.appearance(jdbc, work, place, "보임");
        placeStatus(place, existence, access, checkedOn);

        assertThat(places(work)).singleElement().satisfies(p -> assertThat(p).containsEntry("visitState", expected));
    }

    @Test
    void 상태가_없는_장소는_확인_중이다() throws Exception {
        int work = TestPlaces.work(jdbc, "지어낸 작품", null);
        TestPlaces.appearance(jdbc, work, TestPlaces.place(jdbc, "보임"), "보임");

        assertThat(places(work)).singleElement().satisfies(p -> assertThat(p)
                .containsEntry("visitState", "WAITING").containsEntry("access", "모름"));
    }

    /** 확인한 날, 확인 아이콘, 장면이 있는 장소. 위치를 공개하지 않을 때 나오면 안 되는 글에는 "금지"를 적는다. */
    private int checkedPlace(int work, String locationVisibility) {
        int place = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET location_visibility = ?, address = '지어낸시 가짜동', notice = '승인한 안내'"
                + " WHERE id = ?", locationVisibility, place);
        placeStatus(place, "있음", "자유", LocalDate.of(2026, 5, 1));
        int appearance = TestPlaces.appearance(jdbc, work, place, "보임");
        jdbc.update("UPDATE appearances SET check_icon = '자동' WHERE id = ?", appearance);
        jdbc.update("INSERT INTO scenes (appearance_id, description, text_status) VALUES (?, '금지-장면', '다듬음'),"
                + " (?, '다듬지 않은 금지-장면', '원본')", appearance, appearance);
        return place;
    }

    private void placeStatus(int place, String existence, String access, LocalDate checkedOn) {
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business, last_checked_on)"
                + " VALUES (?, ?, ?, '모름', ?)", place, existence, access, checkedOn);
    }

    private List<Map<String, Object>> places(int work) throws Exception {
        return JsonPath.read(body(work), "$.places");
    }

    private String body(int work) throws Exception {
        return mvc.perform(get("/api/works/" + work)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
    }

    private String notFound(int work) throws Exception {
        return mvc.perform(get("/api/works/" + work)).andExpect(status().isNotFound()).andReturn().getResponse()
                .getContentAsString().replace("/api/works/" + work, "");
    }
}
