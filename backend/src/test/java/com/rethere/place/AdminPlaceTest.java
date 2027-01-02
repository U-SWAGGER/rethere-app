package com.rethere.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.SharedDb;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import java.util.List;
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

/** 관리자의 장소 자료 고치기. 장소와 주소는 모두 지어낸 값이다. */
@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class AdminPlaceTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int admin;
    int place;

    @BeforeEach
    void 관리자와_장소() {
        admin = TestUsers.admin(jdbc);
        place = place("보임");
    }

    @Test
    void 관리자가_아니면_보거나_고칠_수_없다() throws Exception {
        int member = TestUsers.member(jdbc);
        String body = "{\"name\":\"바꾼 이름\"}";

        mvc.perform(get("/api/admin/places")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/places").with(TestUsers.login(member))).andExpect(status().isForbidden());
        mvc.perform(patch(url()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        change(member, body).andExpect(status().isForbidden());
        // 토큰이 없으면 관리자도 고칠 수 없다
        mvc.perform(patch(url()).with(TestUsers.login(admin)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        assertThat(value("places", "name")).isEqualTo("지어낸 장소");
        assertThat(logs()).isEmpty();
    }

    @Test
    void 숨긴_장소도_목록에_나온다() throws Exception {
        int hidden = place("숨김");

        mvc.perform(get("/api/admin/places").with(TestUsers.login(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + hidden + ")].hidden").value(true))
                .andExpect(jsonPath("$[?(@.id == " + place + ")].hidden").value(false))
                .andExpect(jsonPath("$[?(@.id == " + place + ")].state").value("모름"));
    }

    @Test
    void 고친_사람과_이전_값과_새_값과_시각이_남는다() throws Exception {
        change("{\"name\":\"  바꾼 이름 \",\"address\":\"지어낸시 새동 1\",\"state\":\"통제\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("바꾼 이름"))
                .andExpect(jsonPath("$.address").value("지어낸시 새동 1"))
                .andExpect(jsonPath("$.state").value("통제"));

        assertThat(logs()).containsExactly(
                "places.name: 지어낸 장소 → 바꾼 이름",
                "places.address: 지어낸시 가짜동 → 지어낸시 새동 1",
                "places.needs_new_address: true → false",
                "place_status.access: 모름 → 통제");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM change_logs WHERE user_id = ? AND changed_at IS NOT NULL",
                Integer.class, admin)).isEqualTo(4);
        mvc.perform(get("/api/places/" + place)).andExpect(jsonPath("$.name").value("바꾼 이름"))
                .andExpect(jsonPath("$.addressOld").value(false)).andExpect(jsonPath("$.visitState").value("BLOCKED"));
    }

    @Test
    void 보내지_않거나_같은_값은_바꾸지_않고_기록도_없다() throws Exception {
        change("{\"name\":\"지어낸 장소\",\"address\":\"지어낸시 가짜동\",\"state\":\"모름\"}").andExpect(status().isOk());
        assertThat(logs()).isEmpty();

        change("{\"address\":null}").andExpect(status().isOk()).andExpect(jsonPath("$.name").value("지어낸 장소"));
        assertThat(value("places", "address")).isNull();
        assertThat(logs()).contains("places.address: 지어낸시 가짜동 → null");
    }

    @Test
    void 없어진_촬영지로_바꿔도_촬영_사실은_남고_다시_바꿀_수_있다() throws Exception {
        int appearance = TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품", null), place, "보임");

        change("{\"state\":\"없어진 촬영지\"}").andExpect(jsonPath("$.state").value("없어진 촬영지"));
        mvc.perform(get("/api/places/" + place)).andExpect(jsonPath("$.visitState").value("GONE"))
                .andExpect(jsonPath("$.gone").value(true)).andExpect(jsonPath("$.addable").value(false));
        assertThat(jdbc.queryForObject("SELECT visibility FROM appearances WHERE id = ?", String.class, appearance))
                .isEqualTo("보임");
        assertThat(logs()).containsExactly("places.visibility: 보임 → 없어진 촬영지",
                "place_status.existence: 모름 → 없어짐");

        change("{\"state\":\"자유\"}").andExpect(jsonPath("$.state").value("자유"));
        assertThat(value("places", "visibility")).isEqualTo("보임");
        assertThat(value("place_status", "existence")).isEqualTo("있음");
    }

    @Test
    void 상태를_바꿔도_마지막_확인일과_위치_공개는_그대로다() throws Exception {
        change("{\"state\":\"자유\"}").andExpect(jsonPath("$.lastCheckedOn").isEmpty());
        // 방문 가능은 출입으로만 정한다. 리뷰로 확인한 날이 없어도 된다
        mvc.perform(get("/api/places/" + place)).andExpect(jsonPath("$.visitState").value("OPEN"));

        change("{\"state\":\"불가\"}").andExpect(jsonPath("$.locationVisibility").value("EXACT"));
        assertThat(value("places", "location_visibility")).isEqualTo("EXACT");
    }

    @Test
    void 공식_자료가_없으면_비공식만_붙고_관리자가_바꾼_것이_남는다() throws Exception {
        source(TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품", null), place, "보임"), false);

        change("{\"check\":\"OFFICIAL\"}").andExpect(status().isBadRequest());
        change("{\"check\":\"UNVERIFIED\"}").andExpect(jsonPath("$.hasOfficial").value(false));
        assertThat(logs()).isEmpty();

        change("{\"check\":\"UNOFFICIAL\"}").andExpect(status().isOk()).andExpect(jsonPath("$.check").value("UNOFFICIAL"));
        mvc.perform(get("/api/places/" + place)).andExpect(jsonPath("$.check").value("UNOFFICIAL"));
        change("{\"check\":\"UNVERIFIED\"}").andExpect(jsonPath("$.check").value("UNVERIFIED"));
        assertThat(logs()).containsExactly("places.check_icon: 없음 → 관리자", "places.check_icon: 관리자 → 없음");
    }

    @Test
    void 공식_자료가_1건_있으면_공식만_붙는다() throws Exception {
        source(TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품", null), place, "보임"), true);

        change("{\"check\":\"UNOFFICIAL\"}").andExpect(status().isBadRequest());
        change("{\"check\":\"OFFICIAL\"}").andExpect(status().isOk()).andExpect(jsonPath("$.check").value("OFFICIAL"))
                .andExpect(jsonPath("$.hasOfficial").value(true));
        assertThat(logs()).containsExactly("places.check_icon: 없음 → 자동");
    }

    @Test
    void 숨긴_작품의_공식_자료는_세지_않는다() throws Exception {
        source(TestPlaces.appearance(jdbc, TestPlaces.work(jdbc, "지어낸 작품", null), place, "숨김"), true);

        change("{\"check\":\"OFFICIAL\"}").andExpect(status().isBadRequest());
        change("{\"check\":\"UNOFFICIAL\"}").andExpect(status().isOk()).andExpect(jsonPath("$.hasOfficial").value(false));
    }

    private void source(int appearance, boolean official) {
        jdbc.update("INSERT INTO sources (appearance_id, url, source_type, is_official) VALUES (?, 'https://example.com', '기사', ?)",
                appearance, official);
    }

    @Test
    void 숨긴_장소는_상태를_바꿔도_숨긴_채다() throws Exception {
        place = place("숨김");

        for (String state : List.of("없어진 촬영지", "자유")) {
            change("{\"state\":\"" + state + "\"}").andExpect(jsonPath("$.state").value(state))
                    .andExpect(jsonPath("$.hidden").value(true));
            mvc.perform(get("/api/places/" + place)).andExpect(status().isNotFound());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"AREA_ONLY", "HIDDEN"})
    void 위치를_공개하지_않는_장소의_주소는_고칠_수_없다(String locationVisibility) throws Exception {
        jdbc.update("UPDATE places SET location_visibility = ? WHERE id = ?", locationVisibility, place);

        change("{\"name\":\"바꾼 이름\",\"address\":\"지어낸시 가짜로 12\"}").andExpect(status().isBadRequest());
        assertThat(value("places", "address")).isEqualTo("지어낸시 가짜동");
        change("{\"state\":\"통제\"}").andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"name\":\" \"}", "{\"name\":null}", "{\"name\":1}", "{\"name\":\"가\\n나\"}",
        "{\"address\":[]}", "{\"check\":null}", "{\"check\":\"자동\"}", "{\"check\":true}", "{\"state\":null}", "{\"state\":\"숨김\"}", "{\"latitude\":1}",
        "{\"lastCheckedOn\":\"2026-01-01\"}"})
    void 잘못된_값은_400이다(String body) throws Exception {
        change(body).andExpect(status().isBadRequest());
        assertThat(logs()).isEmpty();
    }

    @Test
    void 너무_긴_이름은_400이고_없는_장소는_404다() throws Exception {
        change("{\"name\":\"" + "가".repeat(201) + "\"}").andExpect(status().isBadRequest());
        change("{\"name\":\"" + "가".repeat(200) + "\"}").andExpect(status().isOk());
        place = -1;
        change("{\"name\":\"이름\"}").andExpect(status().isNotFound());
    }

    @Test
    void 고친_사람이_탈퇴해도_기록은_남는다() throws Exception {
        change("{\"name\":\"바꾼 이름\"}").andExpect(status().isOk());
        jdbc.update("DELETE FROM users WHERE id = ?", admin);
        assertThat(logs()).hasSize(1);
    }

    @Test
    void 위치를_숨기면_좌표와_주소가_이력에서도_사라진다() throws Exception {
        int work = TestPlaces.work(jdbc, "지어낸 작품", null);
        int scene = scene(TestPlaces.appearance(jdbc, work, place, "보임"));
        int other = place("보임");
        int otherScene = scene(TestPlaces.appearance(jdbc, work, other, "보임"));
        jdbc.update("UPDATE places SET latitude = 1.5, longitude = 2.5 WHERE id IN (?, ?)", place, other);
        change("{\"address\":\"지어낸시 비밀로 77\"}").andExpect(status().isOk());

        locate("AREA_ONLY", "지어낸시 가짜동", "지어낸 안내").andExpect(status().isOk())
                .andExpect(jsonPath("$.locationVisibility").value("AREA_ONLY"))
                .andExpect(jsonPath("$.address").value("지어낸시 가짜동"));

        assertThat(jdbc.queryForMap("SELECT latitude, longitude FROM places WHERE id = ?", place).values())
                .containsOnlyNulls();
        assertThat(jdbc.queryForMap("SELECT latitude, longitude FROM scenes WHERE id = ?", scene).values())
                .containsOnlyNulls();
        // 고친 값, 고치기 전의 값, 좌표 가운데 어느 것도 이력에 남지 않는다
        assertThat(jdbc.queryForList("SELECT concat_ws('|', old_value, new_value) FROM change_logs", String.class))
                .noneMatch(v -> v.contains("비밀로") || v.contains("가짜동") || v.contains(".5"));
        assertThat(logs()).contains("places.address: 가림 → 가림", "places.address: 가림 → null",
                "places.latitude: 가림 → null", "places.longitude: 가림 → null",
                "places.location_visibility: EXACT → AREA_ONLY");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM change_logs WHERE table_name = 'scenes' AND row_id = ?",
                Integer.class, scene)).isEqualTo(2);
        // 다른 장소는 그대로다
        assertThat(jdbc.queryForObject("SELECT count(*) FROM scenes s, places p WHERE s.id = ? AND p.id = ?"
                + " AND s.latitude IS NOT NULL AND p.latitude IS NOT NULL", Integer.class, otherScene, other)).isOne();

        mvc.perform(get("/api/places/" + place)).andExpect(jsonPath("$.locationOpen").value(false))
                .andExpect(jsonPath("$.address").value("지어낸시 가짜동"))
                .andExpect(jsonPath("$.notice").value("지어낸 안내"))
                .andExpect(jsonPath("$.latitude").isEmpty()).andExpect(jsonPath("$.works[0].scenes").isEmpty());
    }

    @Test
    void 아예_알리지_않으면_주소도_비운다() throws Exception {
        locate("HIDDEN", "지어낸시 비밀로 77", "지어낸 안내").andExpect(status().isOk())
                .andExpect(jsonPath("$.address").isEmpty());
        assertThat(value("places", "address")).isNull();
    }

    @Test
    void 안내_없이_위치를_숨기면_장소가_화면에서_사라진다() throws Exception {
        locate("AREA_ONLY", "지어낸시 가짜동", " ").andExpect(status().isOk());
        mvc.perform(get("/api/places/" + place)).andExpect(status().isNotFound());
    }

    @Test
    void 다시_공개해도_지운_주소와_좌표는_돌아오지_않고_기록은_남는다() throws Exception {
        jdbc.update("UPDATE places SET latitude = 1.5, longitude = 2.5 WHERE id = ?", place);
        locate("HIDDEN", null, "지어낸 안내").andExpect(status().isOk());

        locate("EXACT", "지어낸시 비밀로 77", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.locationVisibility").value("EXACT")).andExpect(jsonPath("$.address").isEmpty())
                .andExpect(jsonPath("$.notice").value("지어낸 안내"));
        assertThat(value("places", "latitude")).isNull();
        assertThat(logs()).contains("places.location_visibility: HIDDEN → EXACT");
        // 이제 주소를 고칠 수 있다
        change("{\"address\":\"지어낸시 새동 1\"}").andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "지어낸시", "지어낸시 가짜로 12", "지어낸시 가짜동 12-3", "지어낸시 가짜로 12 가짜동",
        "지어낸시 가짜로12, 가짜동", "지어낸시 가짜길 3-1 지어낸빌라 2동", "지어낸시 지어낸아파트101동",
        "지어낸시 가짜구 가짜동12-3 가짜상가", "지어낸시 가짜구 가짜동 가짜맨션 가동",
        "지어낸시 가짜구 가짜동 산12-1 옆집 가짜동", "지어낸시 가짜상가", "지어낸시 가짜동(가짜빌라) 가짜동"})
    void 동네까지만_공개할_때_자세한_주소는_400이고_바뀌지_않는다(String address) throws Exception {
        locate("AREA_ONLY", address, "지어낸 안내").andExpect(status().isBadRequest());
        assertThat(value("places", "location_visibility")).isEqualTo("EXACT");
        assertThat(logs()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"지어낸시 가짜동", "지어낸시 가짜로3가", "지어낸시 가짜1동", "지어낸군 가짜읍 가짜리",
        "지어낸도 지어낸시 가짜구 가짜동2가"})
    void 동_이름까지의_주소는_받는다(String address) throws Exception {
        locate("AREA_ONLY", address, "지어낸 안내").andExpect(status().isOk())
                .andExpect(jsonPath("$.address").value(address));
    }

    @Test
    void 위치_공개도_관리자만_바꾸고_없는_값은_400이다() throws Exception {
        mvc.perform(put(url() + "/location").with(TestUsers.login(TestUsers.member(jdbc))).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"visibility\":\"HIDDEN\"}"))
                .andExpect(status().isForbidden());
        locate("숨김", null, null).andExpect(status().isBadRequest());
        locate(null, null, null).andExpect(status().isBadRequest());
        assertThat(value("places", "location_visibility")).isEqualTo("EXACT");
        place = -1;
        locate("HIDDEN", null, null).andExpect(status().isNotFound());
    }

    private ResultActions locate(String visibility, String address, String notice) throws Exception {
        return mvc.perform(put(url() + "/location").with(TestUsers.login(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"visibility\":%s,\"address\":%s,\"notice\":%s}"
                        .formatted(json(visibility), json(address), json(notice))));
    }

    private static String json(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private int scene(int appearance) {
        return jdbc.queryForObject("INSERT INTO scenes (appearance_id, description, latitude, longitude, text_status)"
                + " VALUES (?, '지어낸 장면', 3.5, 4.5, '다듬음') RETURNING id", Integer.class, appearance);
    }

    /** 주소는 옛 행정구역 이름으로 표시되어 있고, 현재 상태의 줄은 없다. */
    private int place(String visibility) {
        int id = TestPlaces.place(jdbc, visibility);
        jdbc.update("UPDATE places SET address = '지어낸시 가짜동', needs_new_address = true WHERE id = ?", id);
        return id;
    }

    private String url() {
        return "/api/admin/places/" + place;
    }

    private ResultActions change(String body) throws Exception {
        return change(admin, body);
    }

    private ResultActions change(int user, String body) throws Exception {
        return mvc.perform(patch(url()).with(TestUsers.login(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String value(String table, String column) {
        return jdbc.queryForObject("SELECT %s FROM %s WHERE %s = ?".formatted(column, table,
                table.equals("places") ? "id" : "place_id"), String.class, place);
    }

    private List<String> logs() {
        return jdbc.queryForList("SELECT table_name || '.' || column_name || ': ' || COALESCE(old_value, 'null') || ' → '"
                + " || COALESCE(new_value, 'null') FROM change_logs WHERE row_id = ? ORDER BY id", String.class, place);
    }
}
