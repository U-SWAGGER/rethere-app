package com.rethere.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 로그인하지 않고 장소를 부른다. 장소와 위치는 모두 지어낸 값이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class PlaceDetailTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 위치를_공개하는_장소는_모두_준다() throws Exception {
        int place = fullPlace("EXACT", "자유");
        jdbc.update("UPDATE places SET latitude = 1.5, longitude = 2.5 WHERE id = ?", place);

        call(place).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("지어낸 장소"))
                .andExpect(jsonPath("$.address").value("지어낸시 가짜동"))
                .andExpect(jsonPath("$.addressOld").value(true))
                .andExpect(jsonPath("$.locationOpen").value(true))
                .andExpect(jsonPath("$.checked").value(true))
                .andExpect(jsonPath("$.latitude").value(1.5))
                .andExpect(jsonPath("$.longitude").value(2.5))
                .andExpect(jsonPath("$.aliases[0]").value("금지-별칭"))
                .andExpect(jsonPath("$.status.lastCheckedOn").value("2026-05-01"))
                .andExpect(jsonPath("$.closedDays.days").value("금지-휴무"))
                .andExpect(jsonPath("$.closedDays.checked").value("2026-04"))
                .andExpect(jsonPath("$.works[0].year").value(2016))
                .andExpect(jsonPath("$.works[0].notice").value("금지-촬영 안내"))
                .andExpect(jsonPath("$.works[0].scenes.length()").value(1))
                .andExpect(jsonPath("$.works[0].scenes[0]").value("금지-장면"))
                .andExpect(jsonPath("$.works[0].sources.length()").value(1))
                .andExpect(jsonPath("$.works[0].sources[0].type").value("기사"))
                .andExpect(jsonPath("$.works[0].sources[0].publishedOn").isEmpty())
                .andExpect(jsonPath("$.works[0].sources[0].url").value("https://example.com/금지"));
    }

    /** DB에 잘못 들어온 값이 있어도 응답에는 없어야 한다. 칸의 이름까지 모두 적어 새 칸이 몰래 늘지 않게 한다. */
    @ParameterizedTest
    @CsvSource({"AREA_ONLY, 자유", "AREA_ONLY, 불가", "HIDDEN, 자유", "HIDDEN, 불가"})
    void 위치를_공개하지_않으면_허용한_값만_준다(String locationVisibility, String access) throws Exception {
        int place = fullPlace(locationVisibility, access);
        String body = body(place);

        assertThat(body).doesNotContain("금지", "3.25", "4.25", "2026-05-01", "2026-04", "example.com");
        Map<String, Object> json = JsonPath.read(body, "$");
        assertThat(json).containsOnlyKeys("id", "name", "type", "notice", "address", "addressOld", "gone", "visitState", "addable",
                "locationOpen", "checked", "latitude", "longitude", "aliases", "status", "closedDays", "works")
                .containsEntry("name", "지어낸 장소").containsEntry("type", "건물").containsEntry("notice", "승인한 안내")
                .containsEntry("address", locationVisibility.equals("HIDDEN") ? null : "지어낸시 가짜동")
                .containsEntry("addressOld", false).containsEntry("locationOpen", false)
                .containsEntry("checked", false).containsEntry("latitude", null).containsEntry("longitude", null)
                .containsEntry("aliases", List.of()).containsEntry("closedDays", null)
                .containsEntry("addable", access.equals("자유"));
        Map<String, Object> work = JsonPath.read(body, "$.works[0]");
        assertThat(work).containsOnlyKeys("id", "title", "type", "year", "notice", "scenes", "sources")
                .containsEntry("title", "지어낸 작품").containsEntry("type", null).containsEntry("year", null)
                .containsEntry("notice", null).containsEntry("scenes", List.of())
                .containsEntry("sources", List.of());
    }

    @Test
    void 출처는_공식_자료부터_주고_웹_주소가_아니면_뺀다() throws Exception {
        int place = TestPlaces.place(jdbc, "보임");
        int shown = TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품", null), place, "보임");
        int hidden = TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "숨긴 작품", null), place, "숨김");
        source(shown, "https://example.com/news-old", false, "2016");
        source(shown, "https://example.com/news-new", false, "2020-01-02");
        source(shown, "https://example.com/official", true, null);
        source(shown, "javascript:alert(1)", true, null);
        source(hidden, "https://example.com/hidden", true, null);

        List<String> urls = JsonPath.read(body(place), "$.works[*].sources[*].url");
        assertThat(urls).containsExactly("https://example.com/official", "https://example.com/news-new",
                "https://example.com/news-old");
    }

    @Test
    void 출입이_불가여도_EXACT면_위치를_준다() throws Exception {
        int place = fullPlace("EXACT", "불가");
        jdbc.update("UPDATE places SET latitude = 1.5, longitude = 2.5 WHERE id = ?", place);

        call(place).andExpect(jsonPath("$.locationOpen").value(true)).andExpect(jsonPath("$.latitude").value(1.5))
                .andExpect(jsonPath("$.status.access").value("불가")).andExpect(jsonPath("$.addable").value(false));
    }

    @Test
    void 숨긴_장소와_없는_번호는_똑같은_404다() throws Exception {
        int hidden = TestPlaces.place(jdbc, "숨김");
        int noNotice = fullPlace("AREA_ONLY", "자유");
        jdbc.update("UPDATE places SET notice = NULL WHERE id = ?", noNotice);

        String none = notFound(-1);
        assertThat(notFound(hidden)).isEqualTo(none);
        // 승인한 안내가 없는 비공개 장소도 통째로 뺀다
        assertThat(notFound(noNotice)).isEqualTo(none);
    }

    @Test
    void 없어진_촬영지는_보여주되_담지_못한다() throws Exception {
        call(TestPlaces.place(jdbc, "없어진 촬영지")).andExpect(status().isOk())
                .andExpect(jsonPath("$.visitState").value("GONE")).andExpect(jsonPath("$.gone").value(true)).andExpect(jsonPath("$.addable").value(false));
    }

    @Test
    void 현재_상태를_모르면_모름이고_담을_수_있다() throws Exception {
        call(TestPlaces.place(jdbc, "보임")).andExpect(jsonPath("$.status.access").value("모름"))
                .andExpect(jsonPath("$.status.lastCheckedOn").isEmpty())
                .andExpect(jsonPath("$.addable").value(true));
    }

    @Test
    void 이곳에서_찍은_작품을_모두_주고_숨긴_촬영_사실은_뺀다() throws Exception {
        int place = TestPlaces.place(jdbc, "보임");
        int unknown = work("조회 수를 모르는 작품", null, place, "보임");
        int few = work("적은 작품", 1, place, "보임");
        int many = work("많은 작품", 9, place, "보임");
        work("숨긴 작품", 99, place, "숨김");
        int[] more = new int[4];
        for (int i = 0; i < more.length; i++) {
            more[i] = work("더 있는 작품", null, place, "보임");
        }

        List<Integer> ids = JsonPath.read(body(place), "$.works[*].id");
        assertThat(ids).containsExactly(many, few, unknown, more[0], more[1], more[2], more[3]);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
        "2022 촬영지 데이터, 2026-04", "NULL, 2026-04", "https://example.com/notice, NULL"})
    void 믿을_수_없는_휴무일은_주지_않는다(String source, String checked) throws Exception {
        int place = fullPlace("EXACT", "자유");
        jdbc.update("UPDATE places SET closed_days_source = ?, closed_days_checked = ? WHERE id = ?",
                source, checked, place);

        call(place).andExpect(status().isOk()).andExpect(jsonPath("$.closedDays").isEmpty());
    }

    /** 모든 칸을 채운 장소. 위치를 공개하지 않을 때 나오면 안 되는 글에는 "금지"를 적는다. 좌표는 장면에만 있다. */
    private int fullPlace(String locationVisibility, String access) {
        int place = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET location_visibility = ?, address = '지어낸시 가짜동', place_type = '건물',"
                + " notice = '승인한 안내', closed_days = '금지-휴무', closed_days_source = 'https://example.com/금지',"
                + " closed_days_checked = '2026-04', open_info = '금지-이용 시간', needs_new_address = true, check_icon = '자동'"
                + " WHERE id = ?",
                locationVisibility, place);
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business, last_checked_on)"
                + " VALUES (?, '있음', ?, '모름', '2026-05-01')", place, access);
        jdbc.update("INSERT INTO place_aliases (place_id, alias) VALUES (?, '금지-별칭')", place);
        int work = TestPlaces.work(jdbc, "지어낸 작품", LocalDate.of(2016, 12, 2));
        int appearance = TestPlaces.appearance(jdbc, work, place, "보임");
        jdbc.update("UPDATE appearances SET notice = '금지-촬영 안내' WHERE id = ?", appearance);
        jdbc.update("INSERT INTO scenes (appearance_id, description, latitude, longitude, text_status)"
                + " VALUES (?, '금지-장면', 3.25, 4.25, '다듬음'), (?, '다듬지 않은 금지-장면', NULL, NULL, '원본')",
                appearance, appearance);
        jdbc.update("INSERT INTO sources (appearance_id, url, source_type, is_official)"
                + " VALUES (?, 'https://example.com/금지', '기사', false)", appearance);
        return place;
    }

    private void source(int appearance, String url, boolean official, String publishedOn) {
        jdbc.update("INSERT INTO sources (appearance_id, url, source_type, is_official, published_on)"
                + " VALUES (?, ?, '기사', ?, ?)", appearance, url, official, publishedOn);
    }

    private int work(String title, Integer yearlyViews, int place, String visibility) {
        int work = TestPlaces.work(jdbc, title, null);
        jdbc.update("UPDATE works SET yearly_views = ? WHERE id = ?", yearlyViews, work);
        TestPlaces.appearance(jdbc, work, place, visibility);
        return work;
    }

    private ResultActions call(int id) throws Exception {
        return mvc.perform(get("/api/places/" + id));
    }

    private String body(int id) throws Exception {
        return call(id).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String notFound(int id) throws Exception {
        return call(id).andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString()
                .replace("/api/places/" + id, "");
    }
}
