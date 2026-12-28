package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 장소와 좌표, 이름은 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class SharedTripTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    int owner;
    int friend;
    int trip;
    int place;

    @BeforeEach
    void 이틀_여행과_일행_둘() {
        owner = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-30', 2)"
                + " RETURNING id", Integer.class);
        join(owner, "OWNER");
        join(friend, "MEMBER");
        place = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET latitude = 1.5, longitude = 2.5 WHERE id = ?", place);
    }

    @Test
    void 만든_사람만_링크를_만들고_다시_만들어도_같은_링크다() throws Exception {
        mvc.perform(post(shareUrl()).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post(shareUrl()).with(TestUsers.login(friend)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(shareUrl()).with(TestUsers.login(TestUsers.member(jdbc))).with(csrf()))
                .andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT share_key FROM trips WHERE id = ?", UUID.class, trip)).isNull();

        String key = share();
        assertThat(share()).isEqualTo(key);
        assertThat(jdbc.queryForList("SELECT record_key::text FROM trip_members", String.class)).doesNotContain(key);
    }

    @Test
    void 로그인하지_않아도_보지만_고칠_수는_없다() throws Exception {
        item(place, null, null, 1, null);
        item(null, "지어낸 점심", "MEAL", 1, null);
        String key = share();

        shared(key).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("지어낸 여행"))
                .andExpect(jsonPath("$.startDate").value("2027-01-30")).andExpect(jsonPath("$.endDate").value("2027-01-31"))
                .andExpect(jsonPath("$.places[*].name", contains("지어낸 장소", "지어낸 점심")))
                .andExpect(jsonPath("$.places[0].placeId").value(place)).andExpect(jsonPath("$.places[0].latitude").value(1.5));

        mvc.perform(patch("/api/shared/" + key).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        // 링크를 받은 회원도 원래 여행의 API로는 볼 수 없다
        mvc.perform(get("/api/trips/" + trip).with(TestUsers.login(TestUsers.member(jdbc)))).andExpect(status().isNotFound());
    }

    /** 새 칸이 생기면 여기서 걸린다. 누구나 보는 것이라 넣어도 되는지 먼저 정하고 고친다. */
    @Test
    void 정한_칸만_준다() throws Exception {
        item(place, null, null, 1, "지어낸 예약 번호");
        String body = body(share());
        Map<String, Object> all = JsonPath.read(body, "$");
        assertThat(all).containsOnlyKeys("title", "startDate", "endDate", "places");
        Map<String, Object> first = JsonPath.read(body, "$.places[0]");
        assertThat(first).containsOnlyKeys("day", "date", "time", "kind", "placeId", "name", "visitState", "access",
                "latitude", "longitude", "closedDays", "memo");
    }

    @Test
    void 정산과_공유_메모와_일행_이름과_숙소를_주지_않고_촬영지의_메모만_준다() throws Exception {
        jdbc.update("UPDATE users SET nickname = '만든이닉네임' WHERE id = ?", owner);
        jdbc.update("UPDATE users SET nickname = '일행닉네임' WHERE id = ?", friend);
        jdbc.update("INSERT INTO trip_members (trip_id, name, status) VALUES (?, '이름만일행', 'NAME_ONLY')", trip);
        as(post("/api/trips/" + trip + "/memos"), "{\"content\":\"공유메모\"}").andExpect(status().isCreated());
        as(post("/api/trips/" + trip + "/expenses"), "{\"name\":\"지출항목\",\"amount\":98765}").andExpect(status().isCreated());
        item(place, null, null, 1, "항목메모");
        item(null, "지어낸 점심", "MEAL", 1, "식사메모");
        item(null, "지어낸숙소", "LODGING", 1, "숙소메모");
        item(null, "지어낸기타", "ETC", null, null);

        String key = share();
        assertThat(body(key)).contains("지어낸 장소", "항목메모").doesNotContain("만든이닉네임", "일행닉네임", "이름만일행", "공유메모",
                "지출항목", "98765", "식사메모", "숙소메모", "지어낸숙소", "지어낸기타", "LODGING", "ETC");
        shared(key).andExpect(jsonPath("$.places", hasSize(2)));
    }

    @Test
    void 볼_수_없게_된_장소는_자리도_남기지_않고_위치를_공개하지_않는_곳은_좌표가_없다() throws Exception {
        item(place, null, null, 1, null);
        int area = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET name = '동까지만', location_visibility = 'AREA_ONLY', notice = '지어낸 안내' WHERE id = ?", area);
        item(area, null, null, 1, null);
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);

        shared(share()).andExpect(jsonPath("$.places[*].name", contains("동까지만")))
                .andExpect(jsonPath("$.places[0].latitude").isEmpty());
    }

    @Test
    void 지운_여행과_없는_키는_열리지_않고_되살리면_다시_열린다() throws Exception {
        String key = share();
        shared(UUID.randomUUID().toString()).andExpect(status().isNotFound());
        shared("abc").andExpect(status().isNotFound());
        shared(String.valueOf(trip)).andExpect(status().isNotFound());

        mvc.perform(delete("/api/trips/" + trip).with(TestUsers.login(owner)).with(csrf())).andExpect(status().isNoContent());
        shared(key).andExpect(status().isNotFound());
        mvc.perform(post(shareUrl()).with(TestUsers.login(owner)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/api/trips/" + trip + "/restore").with(TestUsers.login(owner)).with(csrf()))
                .andExpect(status().isNoContent());
        shared(key).andExpect(status().isOk());
    }

    @Test
    void 가입한_사람만_담는다() throws Exception {
        String url = "/api/shared/" + share() + "/copy";
        String body = "{\"startDate\":\"2027-03-01\"}";
        mvc.perform(post(url).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        copy(url, TestUsers.notJoined(jdbc), body).andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM trips WHERE source_trip_id IS NOT NULL", Integer.class)).isZero();
    }

    @Test
    void 촬영지와_식사와_순서와_며칠째인지만_내_여행으로_담고_원본은_그대로다() throws Exception {
        int second = TestPlaces.place(jdbc, "보임");
        item(second, null, null, 2, "항목메모");
        jdbc.update("UPDATE trip_places SET visit_time = '09:30', warning_checked = true");
        item(null, "지어낸 점심", "MEAL", 2, "식사메모");
        item(null, "지어낸 숙소", "LODGING", 2, null);
        item(place, null, null, 2, null);
        item(second, null, null, null, null);
        as(post("/api/trips/" + trip + "/memos"), "{\"content\":\"공유메모\"}").andExpect(status().isCreated());
        as(post("/api/trips/" + trip + "/expenses"), "{\"name\":\"지출항목\",\"amount\":98765}").andExpect(status().isCreated());
        String key = share();
        String before = rows(trip);

        int me = TestUsers.member(jdbc);
        int mine = copied(key, me, "2027-03-01");

        mvc.perform(get("/api/trips/" + mine).with(TestUsers.login(me))).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("지어낸 여행")).andExpect(jsonPath("$.owner").value(true))
                .andExpect(jsonPath("$.startDate").value("2027-03-01")).andExpect(jsonPath("$.endDate").value("2027-03-02"))
                .andExpect(jsonPath("$.places[*].placeId", contains(second, null, place, second)))
                .andExpect(jsonPath("$.places[*].day", contains(2, 2, 2, null)))
                .andExpect(jsonPath("$.places[1].name").value("지어낸 점심")).andExpect(jsonPath("$.places[1].kind").value("MEAL"))
                .andExpect(jsonPath("$.places[1].memo").isEmpty())
                .andExpect(jsonPath("$.places[0].memo").isEmpty()).andExpect(jsonPath("$.places[0].time").isEmpty())
                .andExpect(jsonPath("$.places[0].warningChecked").value(false));
        assertThat(rows(trip)).isEqualTo(before);
        assertThat(jdbc.queryForList("SELECT user_id FROM trip_members WHERE trip_id = ?", Integer.class, mine))
                .containsExactly(me);
        assertThat(jdbc.queryForObject("SELECT (SELECT count(*) FROM trip_memos WHERE trip_id = t.id)"
                + " + (SELECT count(*) FROM expenses WHERE trip_id = t.id) FROM trips t WHERE id = ?", Integer.class, mine)).isZero();
        // 링크는 따라오지 않는다. 담아온 여행은 비공개로 시작한다
        assertThat(jdbc.queryForMap("SELECT share_key, source_trip_id FROM trips WHERE id = ?", mine))
                .containsEntry("share_key", null).containsEntry("source_trip_id", trip);

        // 서로 따로 고친다
        jdbc.update("DELETE FROM trips WHERE id = ?", trip);
        mvc.perform(get("/api/trips/" + mine).with(TestUsers.login(me))).andExpect(status().isOk())
                .andExpect(jsonPath("$.places", hasSize(4)));
    }

    @Test
    void 볼_수_없거나_없어진_곳은_담지_않는다() throws Exception {
        int hidden = TestPlaces.place(jdbc, "숨김");
        int gone = TestPlaces.place(jdbc, "보임");
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '없어짐', '모름', '모름')", gone);
        for (int p : List.of(hidden, gone, place)) {
            item(p, null, null, 1, null);
        }
        int mine = copied(share(), friend, "2027-03-01");
        assertThat(jdbc.queryForList("SELECT place_id FROM trip_places WHERE trip_id = ?", Integer.class, mine))
                .containsExactly(place);
    }

    @Test
    void 새_날짜가_쉬는_날이면_알린다() throws Exception {
        jdbc.update("UPDATE places SET closed_days = '월요일', closed_days_source = 'https://example.com',"
                + " closed_days_checked = '2026-12' WHERE id = ?", place);
        item(place, null, null, 1, null);
        String key = share();
        // 2027년 3월 1일은 월요일이다
        for (var day : Map.of("2027-03-01", 1, "2027-03-02", 0).entrySet()) {
            int mine = copied(key, friend, day.getKey());
            mvc.perform(get("/api/trips/" + mine).with(TestUsers.login(friend)))
                    .andExpect(jsonPath("$.places[0].warnings", hasSize(day.getValue())))
                    .andExpect(jsonPath("$.places[0].warningChecked").value(false));
        }
    }

    @Test
    void 가는_날이_없거나_이상하면_400이고_지운_여행은_404다() throws Exception {
        String url = "/api/shared/" + share() + "/copy";
        for (String body : List.of("{}", "{\"startDate\":null}", "{\"startDate\":\"내일\"}", "{\"startDate\":\"0001-01-01\"}")) {
            copy(url, friend, body).andExpect(status().isBadRequest());
        }
        String body = "{\"startDate\":\"2027-03-01\"}";
        copy("/api/shared/" + UUID.randomUUID() + "/copy", friend, body).andExpect(status().isNotFound());
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        copy(url, friend, body).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM trips WHERE source_trip_id IS NOT NULL", Integer.class)).isZero();
    }

    private ResultActions copy(String url, int user, String body) throws Exception {
        entities.clear();
        return mvc.perform(post(url).with(TestUsers.login(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private int copied(String key, int user, String startDate) throws Exception {
        int id = JsonPath.read(copy("/api/shared/" + key + "/copy", user, "{\"startDate\":\"" + startDate + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        entities.clear();
        return id;
    }

    private String rows(int tripId) {
        return jdbc.queryForList("SELECT t.*, p.* FROM trips t JOIN trip_places p ON p.trip_id = t.id WHERE t.id = ?"
                + " ORDER BY p.id", tripId).toString();
    }

    private String shareUrl() {
        return "/api/trips/" + trip + "/share";
    }

    private String share() throws Exception {
        return JsonPath.read(mvc.perform(post(shareUrl()).with(TestUsers.login(owner)).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.key");
    }

    private ResultActions shared(String key) throws Exception {
        // 시험은 한 트랜잭션이라, 비우지 않으면 SQL로 바꾸기 전의 장소가 보인다
        entities.clear();
        return mvc.perform(get("/api/shared/" + key));
    }

    private String body(String key) throws Exception {
        return shared(key).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private ResultActions as(MockHttpServletRequestBuilder request, String body)
            throws Exception {
        return mvc.perform(request.with(TestUsers.login(owner)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void item(Integer placeId, String name, String kind, Integer day, String memo) {
        jdbc.update("INSERT INTO trip_places (trip_id, day, position, place_id, name, kind, memo)"
                + " VALUES (?, ?, (SELECT count(*) FROM trip_places), ?, ?, ?, ?)", trip, day, placeId, name, kind, memo);
    }

    private void join(int user, String role) {
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, 'JOINED', now(), gen_random_uuid())", trip, user, role);
    }
}
