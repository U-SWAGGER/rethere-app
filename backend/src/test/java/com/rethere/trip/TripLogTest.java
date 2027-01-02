package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.SharedDb;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** 장소와 작품, 이름은 모두 지어낸 것이다. 여행은 2026년 3월 10일부터 사흘이고 이미 끝났다. */
@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class TripLogTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    int me;
    int friend;
    int trip;
    int place;
    int work;

    @BeforeEach
    void 끝난_여행과_일행_둘() {
        me = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = '쓴사람' WHERE id = ?", me);
        jdbc.update("UPDATE users SET nickname = '일행닉네임' WHERE id = ?", friend);
        trip = trip();
        join(trip, me, "OWNER", "JOINED");
        join(trip, friend, "MEMBER", "JOINED");
        work = TestPlaces.work(jdbc, "지어낸 작품", LocalDate.of(2016, 12, 2));
        place = place("첫 장소");
        add(trip, place);
    }

    @Test
    void 로그인하지_않아도_보고_방문한_순서대로_모인다() throws Exception {
        int second = place("둘째 장소");
        add(trip, second);
        review(me, second, null, "2026-03-12");
        int first = review(me, place, null, "2026-03-10");
        jdbc.update("INSERT INTO review_works (review_id, work_id) VALUES (?, ?)", first, work);
        jdbc.update("INSERT INTO scenes (appearance_id, description, text_status) SELECT id, '지어낸 장면', '다듬음'"
                + " FROM appearances WHERE place_id = ?", place);
        jdbc.update("INSERT INTO scenes (appearance_id, description) SELECT id, '다듬지 않은 장면' FROM appearances"
                + " WHERE place_id = ?", second);

        log(me).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("지어낸 여행"))
                .andExpect(jsonPath("$.nickname").value("쓴사람")).andExpect(jsonPath("$.startDate").value("2026-03-10"))
                .andExpect(jsonPath("$.endDate").value("2026-03-12"))
                .andExpect(jsonPath("$.reviews[*].name", contains("첫 장소", "둘째 장소")))
                .andExpect(jsonPath("$.reviews[0].works", contains("지어낸 작품")))
                .andExpect(jsonPath("$.reviews[0].then.year").value(2016))
                .andExpect(jsonPath("$.reviews[0].then.text").value("지어낸 장면"))
                .andExpect(jsonPath("$.reviews[1].then").value(nullValue()));
    }

    @Test
    void 쓴_사람에게도_다른_사람에게도_닉네임_태그를_주지_않는다() throws Exception {
        jdbc.update("UPDATE users SET tag = 'P4R7TW' WHERE id = ?", me);
        jdbc.update("UPDATE users SET tag = 'M9N3VX' WHERE id = ?", friend);
        review(me, place, trip, "2026-03-10");
        String key = key(trip, me);

        String mine = mvc.perform(get("/api/logs/" + key).with(TestUsers.login(me))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        for (String body : List.of(body(key), mine)) {
            assertThat(body).contains("쓴사람").doesNotContain("P4R7TW", "M9N3VX");
        }
    }

    /** 새 칸이 생기면 여기서 걸린다. 누구나 보는 것이라 넣어도 되는지 먼저 정하고 고친다. */
    @Test
    void 다른_사람에게는_정한_칸만_준다() throws Exception {
        review(me, place, trip, "2026-03-10");
        String body = body(key(trip, me));
        Map<String, Object> all = JsonPath.read(body, "$");
        assertThat(all).containsOnlyKeys("title", "nickname", "startDate", "endDate", "copyable", "reviews", "mine");
        assertThat(all.get("mine")).isNull();
        Map<String, Object> first = JsonPath.read(body, "$.reviews[0]");
        assertThat(first).containsOnlyKeys("placeId", "name", "address", "visitedOn", "rating", "status", "works", "tags",
                "content", "edited", "photos", "then");
    }

    @Test
    void 정산과_메모와_일정과_일행과_번호와_다른_키를_주지_않는다() throws Exception {
        review(me, place, null, "2026-03-10");
        add(trip, place("리뷰 없는 장소"));
        jdbc.update("INSERT INTO trip_places (trip_id, day, position, name, kind, memo) VALUES (?, 1, 9, '지어낸숙소', 'LODGING', '항목메모')", trip);
        jdbc.update("UPDATE trips SET share_key = gen_random_uuid() WHERE id = ?", trip);
        as(me, post("/api/trips/" + trip + "/memos"), "{\"content\":\"공유메모\"}").andExpect(status().isCreated());
        as(me, post("/api/trips/" + trip + "/expenses"), "{\"name\":\"지출항목\",\"amount\":98765}").andExpect(status().isCreated());
        jdbc.update("UPDATE status_checks SET answer = 'OTHER', note = '관리자만 볼 글' WHERE place_id = ?", place);

        String body = body(key(trip, me));
        assertThat(body).contains("첫 장소").doesNotContain("리뷰 없는 장소", "지어낸숙소", "항목메모", "공유메모", "지출항목",
                "98765", "일행닉네임", "관리자만 볼 글", "tripId", "userId", String.valueOf(trip), String.valueOf(me),
                key(trip, friend), jdbc.queryForObject("SELECT share_key::text FROM trips WHERE id = ?", String.class, trip));
    }

    @Test
    void 리뷰가_없으면_다른_사람에게는_제목만_준다() throws Exception {
        String body = body(key(trip, me));
        assertThat(body).doesNotContain("쓴사람", "2026", "첫 장소");
        log(me).andExpect(jsonPath("$.title").value("지어낸 여행")).andExpect(jsonPath("$.nickname").value(nullValue()))
                .andExpect(jsonPath("$.startDate").value(nullValue())).andExpect(jsonPath("$.copyable").value(false))
                .andExpect(jsonPath("$.reviews", empty())).andExpect(jsonPath("$.mine").value(nullValue()));
    }

    @Test
    void 추측할_수_있는_번호와_다른_링크의_키로는_열리지_않는다() throws Exception {
        String share = jdbc.queryForObject("UPDATE trips SET share_key = gen_random_uuid(), invite_key = gen_random_uuid(),"
                + " invite_expires_at = now() WHERE id = ? RETURNING share_key::text", String.class, trip);
        String invite = jdbc.queryForObject("SELECT invite_key::text FROM trips WHERE id = ?", String.class, trip);
        for (Object key : List.of(trip, me, share, invite, UUID.randomUUID(), "아무거나")) {
            mvc.perform(get("/api/logs/{key}", key)).andExpect(status().isNotFound());
        }
        assertThat(key(trip, me)).isNotEqualTo(key(trip, friend));
    }

    @Test
    void 내가_쓴_리뷰만_나오고_일행의_기록은_따로다() throws Exception {
        review(me, place, null, "2026-03-10");
        int other = place("일행만 쓴 장소");
        add(trip, other);
        review(friend, other, null, "2026-03-11");

        log(me).andExpect(jsonPath("$.reviews[*].name", contains("첫 장소")));
        log(friend).andExpect(jsonPath("$.nickname").value("일행닉네임"))
                .andExpect(jsonPath("$.reviews[*].name", contains("일행만 쓴 장소")));
    }

    @Test
    void 일정에_담은_곳의_이_여행_리뷰만_넣는다() throws Exception {
        int notAdded = place("일정에 없는 장소");
        review(me, notAdded, null, "2026-03-11");
        review(me, notAdded, trip, "2026-03-11");
        // 여행 전과 뒤에 다녀온 것, 같은 날이어도 다른 여행에서 쓴 것
        review(me, place, null, "2026-03-09");
        review(me, place, null, "2026-03-13");
        int another = trip();
        join(another, me, "OWNER", "JOINED");
        review(me, place, another, "2026-03-11");
        log(me).andExpect(jsonPath("$.reviews", empty()));

        // 이 여행에서 바로 쓴 것은 날짜가 달라도 들어간다
        review(me, place, trip, "2026-03-20");
        log(me).andExpect(jsonPath("$.reviews[*].visitedOn", contains("2026-03-20")));
        jdbc.update("DELETE FROM trip_places WHERE trip_id = ?", trip);
        log(me).andExpect(jsonPath("$.reviews", empty()));
    }

    @Test
    void 고치거나_지우면_바로_바뀐다() throws Exception {
        int id = review(me, place, null, "2026-03-10");
        as(me, patch("/api/reviews/" + id), "{\"visitedOn\":\"2026-03-11\",\"rating\":2,\"status\":\"CHANGED\","
                + "\"noWork\":true,\"content\":\"고친 글\"}").andExpect(status().isNoContent());
        log(me).andExpect(jsonPath("$.reviews[0].content").value("고친 글")).andExpect(jsonPath("$.reviews[0].rating").value(2))
                .andExpect(jsonPath("$.reviews[0].edited").value(true)).andExpect(jsonPath("$.reviews[0].status").value("CHANGED"));
        mvc.perform(delete("/api/reviews/" + id).with(TestUsers.login(me)).with(csrf())).andExpect(status().isNoContent());
        log(me).andExpect(jsonPath("$.reviews", empty()));
    }

    @Test
    void 숨기거나_위치를_공개하지_않는_장소와_숨긴_작품은_나오지_않는다() throws Exception {
        int id = review(me, place, null, "2026-03-10");
        jdbc.update("INSERT INTO review_works (review_id, work_id) VALUES (?, ?)", id, work);
        jdbc.update("UPDATE appearances SET visibility = '숨김' WHERE place_id = ?", place);
        log(me).andExpect(jsonPath("$.reviews[0].works", empty()));

        for (String change : List.of("location_visibility = 'AREA_ONLY'", "location_visibility = 'EXACT', visibility = '숨김'")) {
            jdbc.update("UPDATE places SET " + change + " WHERE id = ?", place);
            assertThat(body(key(trip, me))).doesNotContain("첫 장소", "쓴사람");
            // 나에게도 리뷰를 써 달라고 하지 않는다
            mine().andExpect(jsonPath("$.reviews", empty())).andExpect(jsonPath("$.mine.waiting", empty()));
        }
    }

    @Test
    void 지운_여행과_참여하지_않은_사람과_나간_사람의_기록은_없다() throws Exception {
        String mine = key(trip, me);
        String friends = key(trip, friend);
        jdbc.update("UPDATE trip_members SET status = 'LEFT' WHERE user_id = ?", friend);
        mvc.perform(get("/api/logs/" + friends)).andExpect(status().isNotFound());
        jdbc.update("UPDATE trip_members SET status = 'INVITED' WHERE user_id = ?", friend);
        mvc.perform(get("/api/logs/" + friends)).andExpect(status().isNotFound());
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        mvc.perform(get("/api/logs/" + mine)).andExpect(status().isNotFound());
        mvc.perform(copyRequest(mine)).andExpect(status().isNotFound());
    }

    @Test
    void 나간_뒤_3일_동안만_열리고_나간_사람에게는_남은_일정을_알려_주지_않는다() throws Exception {
        String key = key(trip, friend);
        review(friend, place, null, "2026-03-10");
        add(trip, place("안 쓴 장소"));
        jdbc.update("UPDATE trip_members SET status = 'LEFT', left_at = now() - interval '71 hours' WHERE user_id = ?", friend);
        log(friend).andExpect(status().isOk()).andExpect(jsonPath("$.reviews", hasSize(1)));
        as(friend, get("/api/logs/" + key), "").andExpect(jsonPath("$.mine").value(nullValue()));
        assertThat(body(key)).doesNotContain("안 쓴 장소");

        jdbc.update("UPDATE trip_members SET left_at = now() - interval '73 hours' WHERE user_id = ?", friend);
        mvc.perform(get("/api/logs/" + key)).andExpect(status().isNotFound());
        mvc.perform(copyRequest(key)).andExpect(status().isNotFound());
    }

    @Test
    void 아직_안_쓴_곳은_날짜가_지난_뒤에_나에게만_알린다() throws Exception {
        review(me, place, null, "2026-03-10");
        int left = place("안 쓴 장소");
        add(trip, left);
        int gone = TestPlaces.place(jdbc, "없어진 촬영지");
        add(trip, gone);

        mine().andExpect(jsonPath("$.mine.tripId").value(trip)).andExpect(jsonPath("$.mine.waiting[*].placeId", contains(left)));
        as(friend, get("/api/logs/" + key(trip, me)), "").andExpect(jsonPath("$.mine").value(nullValue()));

        // 사흘 여행의 둘째 날이면 첫날 간 곳만 알린다. 날짜를 안 정한 곳은 여행이 끝나야 한다
        String today = "(now() AT TIME ZONE 'Asia/Seoul')::date";
        jdbc.update("UPDATE trips SET start_date = " + today + " - 1 WHERE id = ?", trip);
        mine().andExpect(jsonPath("$.mine.waiting[*].placeId", hasItem(left)));
        jdbc.update("UPDATE trip_places SET day = NULL WHERE place_id = ?", left);
        mine().andExpect(jsonPath("$.mine.waiting[*].placeId", not(hasItem(left))));
        jdbc.update("UPDATE trip_places SET day = 1 WHERE place_id = ?", left);
        jdbc.update("UPDATE trips SET start_date = " + today + " WHERE id = ?", trip);
        mine().andExpect(jsonPath("$.mine.waiting", empty()));
    }

    @Test
    void 기록에_리뷰의_사진_번호가_있다() throws Exception {
        int id = review(me, place, null, "2026-03-10");
        int photo = jdbc.queryForObject("INSERT INTO review_photos (review_id, file) VALUES (?, gen_random_uuid())"
                + " RETURNING id", Integer.class, id);
        log(me).andExpect(jsonPath("$.reviews[0].photos", contains(photo)));
    }

    @Test
    void 여행을_보는_일행에게_자기_기록의_키를_준다() throws Exception {
        for (int user : List.of(me, friend)) {
            as(user, get("/api/trips/" + trip), "").andExpect(jsonPath("$.logKey").value(key(trip, user)));
        }
    }

    @Test
    void 기록에_보이는_촬영지만_내_일정으로_담는다() throws Exception {
        String key = key(trip, me);
        mvc.perform(post("/api/logs/" + key + "/copy").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"startDate\":\"2027-02-01\"}")).andExpect(status().isUnauthorized());
        mvc.perform(copyRequest(key)).andExpect(status().isConflict());

        review(me, place, null, "2026-03-10");
        add(trip, place("리뷰 없는 장소"));
        log(me).andExpect(jsonPath("$.copyable").value(true));
        int copied = JsonPath.read(mvc.perform(copyRequest(key)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(), "$.id");
        as(friend, get("/api/trips/" + copied), "").andExpect(jsonPath("$.owner").value(true))
                .andExpect(jsonPath("$.startDate").value("2027-02-01")).andExpect(jsonPath("$.places", hasSize(1)))
                .andExpect(jsonPath("$.places[0].name").value("첫 장소")).andExpect(jsonPath("$.places[0].day").value(1));
        mvc.perform(copyRequest(key).content("{}")).andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder copyRequest(String key) {
        return post("/api/logs/" + key + "/copy").with(TestUsers.login(friend)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"startDate\":\"2027-02-01\"}");
    }

    private int trip() {
        return jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2026-03-10', 3)"
                + " RETURNING id", Integer.class);
    }

    private void join(int tripId, int user, String role, String status) {
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, now(), gen_random_uuid())", tripId, user, role, status);
    }

    private int place(String name) {
        int id = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET name = ? WHERE id = ?", name, id);
        TestPlaces.appearance(jdbc, work, id, "보임");
        return id;
    }

    private void add(int tripId, int placeId) {
        jdbc.update("INSERT INTO trip_places (trip_id, day, position, place_id) VALUES (?, 1, 1, ?)", tripId, placeId);
    }

    private int review(int user, int placeId, Integer tripId, String visitedOn) {
        int id = jdbc.queryForObject("INSERT INTO reviews (user_id, place_id, trip_id, visited_on, rating, no_work)"
                + " VALUES (?, ?, ?, ?::date, 5, false) RETURNING id", Integer.class, user, placeId, tripId, visitedOn);
        jdbc.update("INSERT INTO status_checks (place_id, checked_on, answer, source, review_id, applied)"
                + " VALUES (?, ?::date, 'SAME', 'REVIEW', ?, true)", placeId, visitedOn, id);
        return id;
    }

    private String key(int tripId, int user) {
        return jdbc.queryForObject("SELECT record_key::text FROM trip_members WHERE trip_id = ? AND user_id = ?",
                String.class, tripId, user);
    }

    private ResultActions log(int user) throws Exception {
        entities.clear();
        return mvc.perform(get("/api/logs/" + key(trip, user)));
    }

    private ResultActions mine() throws Exception {
        return as(me, get("/api/logs/" + key(trip, me)), "");
    }

    private String body(String key) throws Exception {
        entities.clear();
        return mvc.perform(get("/api/logs/" + key)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private ResultActions as(int user, MockHttpServletRequestBuilder request, String json) throws Exception {
        entities.clear();
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
