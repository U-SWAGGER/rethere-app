package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
class TripPlaceTest {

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
    /** 2027-01-30부터 사흘. */
    int trip;
    int place;

    @BeforeEach
    void 사흘_여행과_장소_하나() {
        owner = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        trip = newTrip();
        join(trip, owner, "OWNER", "JOINED");
        place = TestPlaces.place(jdbc, "보임");
        jdbc.update("UPDATE places SET latitude = 1.5, longitude = 2.5 WHERE id = ?", place);
    }

    @Test
    void 날짜는_출발_날짜와_며칠째로_계산하고_담은_순서대로_준다() throws Exception {
        add("{\"placeId\":%d}".formatted(place)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.day").value(nullValue())).andExpect(jsonPath("$.date").value(nullValue()));
        add("{\"placeId\":%d,\"day\":3,\"time\":\"09:30\",\"memo\":\" 표 먼저 끊기 \"}".formatted(place))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.date").value("2027-02-01")).andExpect(jsonPath("$.time").value("09:30"))
                .andExpect(jsonPath("$.memo").value("표 먼저 끊기")).andExpect(jsonPath("$.kind").value("PLACE"))
                .andExpect(jsonPath("$.name").value("지어낸 장소")).andExpect(jsonPath("$.placeId").value(place))
                .andExpect(jsonPath("$.latitude").value(1.5)).andExpect(jsonPath("$.hidden").value(false));
        add("{\"name\":\" 지어낸 숙소 \",\"kind\":\"LODGING\",\"day\":1}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("지어낸 숙소")).andExpect(jsonPath("$.kind").value("LODGING"))
                .andExpect(jsonPath("$.placeId").value(nullValue())).andExpect(jsonPath("$.latitude").value(nullValue()));
        add("{\"name\":\"점심\",\"kind\":\"MEAL\",\"day\":1,\"time\":\"08:00\"}").andExpect(status().isCreated());

        // 시간이 일러도 담은 순서를 지킨다. 날짜를 안 정한 것은 맨 뒤다
        detail().andExpect(jsonPath("$.title").value("지어낸 여행"))
                .andExpect(jsonPath("$.places[*].name", contains("지어낸 숙소", "점심", "지어낸 장소", "지어낸 장소")))
                .andExpect(jsonPath("$.places[*].day", contains(1, 1, 3, null)))
                .andExpect(jsonPath("$.placeCount").value(2));
    }

    @Test
    void 숨긴_곳과_없어진_곳과_불가인_곳과_없는_번호는_똑같이_담기지_않는다() throws Exception {
        int gone = TestPlaces.place(jdbc, "보임");
        mark(gone, "없어짐", "자유");
        int blocked = TestPlaces.place(jdbc, "보임");
        mark(blocked, "있음", "불가");
        for (int id : new int[] {TestPlaces.place(jdbc, "숨김"), TestPlaces.place(jdbc, "없어진 촬영지"), gone, blocked, -1}) {
            add("{\"placeId\":%d}".formatted(id)).andExpect(status().isConflict());
        }
        detail().andExpect(jsonPath("$.places", hasSize(0)));
    }

    @Test
    void 담은_뒤에_숨김이나_불가가_되면_이름과_위치_없이_자리만_남는다() throws Exception {
        add("{\"placeId\":%d,\"day\":1,\"memo\":\"지어낸 메모\"}".formatted(place)).andExpect(status().isCreated());

        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);
        onlySlotLeft();

        jdbc.update("UPDATE places SET visibility = '보임' WHERE id = ?", place);
        mark(place, "있음", "불가");
        onlySlotLeft();
    }

    @Test
    void 마지막으로_고친_사람과_시각을_준다() throws Exception {
        join(trip, friend, "MEMBER", "JOINED");
        jdbc.update("UPDATE users SET nickname = '현우' WHERE id = ?", friend);
        detail().andExpect(jsonPath("$.edited").value(nullValue()));

        int lunch = meal("점심", "1");
        detail().andExpect(jsonPath("$.edited.me").value(true));
        var place = "/api/trips/" + trip + "/places/" + lunch;
        for (var request : java.util.List.of(json(post("/api/trips/" + trip + "/places"), "{\"name\":\"저녁\",\"kind\":\"MEAL\"}"),
                json(patch(place), "{\"order\":1}"),
                json(patch("/api/trips/" + trip), "{\"title\":\"새 이름\",\"startDate\":\"2027-01-30\"}"), delete(place))) {
            jdbc.update("UPDATE trips SET updated_by = NULL, updated_at = NULL WHERE id = ?", trip);
            as(friend, request).andExpect(status().is2xxSuccessful());
            detail().andExpect(jsonPath("$.edited.name").value("현우")).andExpect(jsonPath("$.edited.me").value(false))
                    .andExpect(jsonPath("$.edited.at").isNotEmpty());
        }

        // 저장하지 않았으면 고친 사람도 그대로다
        add("{\"name\":\"점심\",\"kind\":\"없는 종류\"}").andExpect(status().isBadRequest());
        as(owner, delete(place)).andExpect(status().isNotFound());
        detail().andExpect(jsonPath("$.edited.name").value("현우"));

        jdbc.update("UPDATE trip_members SET user_id = NULL, record_key = NULL, status = 'LEFT' WHERE user_id = ?", friend);
        detail().andExpect(jsonPath("$.edited.name").value(nullValue())).andExpect(jsonPath("$.edited.me").value(false));
    }

    private void onlySlotLeft() throws Exception {
        // 고친 시각이 "01.5"초처럼 좌표와 같은 글자가 되면 새지 않았는데도 실패한다
        jdbc.update("UPDATE trips SET updated_by = NULL, updated_at = NULL WHERE id = ?", trip);
        String body = detail().andExpect(jsonPath("$.places[0].hidden").value(true))
                .andExpect(jsonPath("$.places[0].memo").value("지어낸 메모"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("지어낸 장소", "1.5", "2.5", "\"placeId\":" + place);
    }

    @Test
    void 담은_뒤에_없어지면_이름과_함께_알리고_뺄_수_있다() throws Exception {
        int id = idOf(add("{\"placeId\":%d,\"day\":1}".formatted(place)));
        jdbc.update("UPDATE places SET visibility = '없어진 촬영지' WHERE id = ?", place);
        mark(place, "없어짐", "불가");

        detail().andExpect(jsonPath("$.places[0].visitState").value("GONE"))
                .andExpect(jsonPath("$.places[0].name").value("지어낸 장소"));
        as(owner, delete("/api/trips/" + trip + "/places/" + id)).andExpect(status().isNoContent());
        detail().andExpect(jsonPath("$.places", hasSize(0)));
        as(owner, delete("/api/trips/" + trip + "/places/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void 위치를_공개하지_않는_곳은_담겨도_좌표가_없다() throws Exception {
        jdbc.update("UPDATE places SET latitude = NULL, longitude = NULL, location_visibility = 'AREA_ONLY',"
                + " notice = '지어낸 안내' WHERE id = ?", place);
        add("{\"placeId\":%d}".formatted(place)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("지어낸 장소")).andExpect(jsonPath("$.latitude").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"placeId\":\"1\"}",
            "{\"placeId\":PLACE,\"name\":\"점심\",\"kind\":\"MEAL\"}",
            "{\"placeId\":PLACE,\"kind\":\"MEAL\"}",
            "{\"name\":\"점심\"}",
            "{\"name\":\"점심\",\"kind\":\"PLACE\"}",
            "{\"name\":\" \",\"kind\":\"MEAL\"}",
            "{\"name\":\"가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차가\",\"kind\":\"MEAL\"}",
            "{\"placeId\":PLACE,\"day\":0}",
            "{\"placeId\":PLACE,\"day\":4}",
            "{\"placeId\":PLACE,\"day\":\"1\"}",
            "{\"placeId\":PLACE,\"time\":\"24:00\"}",
            "{\"placeId\":PLACE,\"time\":930}",
            "{\"placeId\":PLACE,\"memo\":\"한 줄\\n두 줄\"}"})
    void 잘못된_값은_저장하지_않는다(String body) throws Exception {
        add(body.replace("PLACE,", place + ",")).andExpect(status().isBadRequest());
        detail().andExpect(jsonPath("$.places", hasSize(0)));
    }

    @Test
    void 순서를_바꾸면_그날_안에서만_바뀌고_그대로_남는다() throws Exception {
        int a = meal("가", "1");
        int b = meal("나", "1");
        int c = meal("다", "1");
        meal("라", "2");

        edit(c, "{\"order\":1}").andExpect(status().isOk());
        order("다", "가", "나", "라");
        edit(c, "{\"order\":2}").andExpect(status().isOk());
        order("가", "다", "나", "라");
        // 끝을 넘으면 맨 뒤다
        edit(a, "{\"order\":2147483647}").andExpect(status().isOk());
        order("다", "나", "가", "라");
        // 앞의 것을 빼서 번호가 비어도 몇 번째인지로 센다
        as(owner, delete("/api/trips/" + trip + "/places/" + c)).andExpect(status().isNoContent());
        edit(a, "{\"order\":1}").andExpect(status().isOk());
        order("가", "나", "라");
        // 순서를 바꾼 뒤에 담은 것은 맨 뒤다
        meal("마", "1");
        order("가", "나", "마", "라");
        edit(b, "{\"order\":3}").andExpect(status().isOk());
        order("가", "마", "나", "라");
    }

    @Test
    void 날짜를_어디로든_옮기고_옮긴_날의_맨_뒤나_고른_자리에_놓는다() throws Exception {
        int a = idOf(add("{\"placeId\":%d}".formatted(place)));
        meal("가", "3");
        meal("나", "3");

        edit(a, "{\"day\":3}").andExpect(status().isOk()).andExpect(jsonPath("$.date").value("2027-02-01"));
        order("가", "나", "지어낸 장소");
        // 같은 날짜를 다시 보내면 자리를 바꾸지 않는다
        edit(a, "{\"order\":1}").andExpect(status().isOk());
        edit(a, "{\"day\":3}").andExpect(status().isOk());
        order("지어낸 장소", "가", "나");
        edit(a, "{\"day\":null}").andExpect(status().isOk()).andExpect(jsonPath("$.date").value(nullValue()));
        order("가", "나", "지어낸 장소");
        edit(a, "{\"day\":3,\"order\":2}").andExpect(status().isOk());
        order("가", "지어낸 장소", "나");
    }

    @Test
    void 보낸_칸만_고치고_시간과_메모는_비울_수_있다() throws Exception {
        int id = idOf(add("{\"name\":\"점심\",\"kind\":\"MEAL\",\"day\":2,\"time\":\"12:00\",\"memo\":\"지어낸 메모\"}"));

        edit(id, "{\"time\":null}").andExpect(status().isOk()).andExpect(jsonPath("$.time").value(nullValue()))
                .andExpect(jsonPath("$.memo").value("지어낸 메모")).andExpect(jsonPath("$.day").value(2));
        edit(id, "{\"time\":\"18:30\",\"memo\":\" \",\"name\":\" 저녁 \",\"kind\":\"ETC\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.time").value("18:30")).andExpect(jsonPath("$.memo").value(nullValue()))
                .andExpect(jsonPath("$.name").value("저녁")).andExpect(jsonPath("$.kind").value("ETC"));
        edit(id, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.time").value("18:30"))
                .andExpect(jsonPath("$.name").value("저녁"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"day\":0}", "{\"day\":4}", "{\"day\":\"1\"}", "{\"time\":\"9:30\"}", "{\"memo\":1}",
            "{\"order\":0}", "{\"order\":null}", "{\"order\":\"1\"}",
            "{\"name\":\" \"}", "{\"name\":null}", "{\"kind\":null}", "{\"kind\":\"PLACE\"}"})
    void 잘못된_값으로는_고치지_않는다(String body) throws Exception {
        int id = meal("가", "1");
        edit(id, body).andExpect(status().isBadRequest());
        detail().andExpect(jsonPath("$.places[0].name").value("가")).andExpect(jsonPath("$.places[0].kind").value("MEAL"))
                .andExpect(jsonPath("$.places[0].day").value(1));
    }

    @Test
    void 촬영지는_이름과_종류를_고칠_수_없다() throws Exception {
        int id = idOf(add("{\"placeId\":%d}".formatted(place)));
        edit(id, "{\"name\":\"다른 이름\"}").andExpect(status().isBadRequest());
        edit(id, "{\"kind\":\"MEAL\"}").andExpect(status().isBadRequest());
    }

    @Test
    void 볼_수_없게_된_곳을_옮겨도_이름과_위치를_알리지_않는다() throws Exception {
        int id = idOf(add("{\"placeId\":%d,\"day\":1}".formatted(place)));
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);
        String body = edit(id, "{\"day\":2}").andExpect(status().isOk()).andExpect(jsonPath("$.hidden").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("지어낸 장소", "1.5", "2.5", "\"placeId\":" + place);
    }

    // 여행의 첫날 2027-01-30은 토요일, 이튿날은 일요일, 사흗날은 월요일이다
    @Test
    void 쉬는_날이면_경고하고_확인해야_담는다() throws Exception {
        closed("월요일, 1월 1일", "지어낸 출처");
        String monday = "{\"placeId\":%d,\"day\":3".formatted(place);
        add(monday + "}").andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.warnings", contains("CLOSED")));
        add(monday + ",\"confirmed\":\"true\"}").andExpect(status().isUnprocessableContent());
        detail().andExpect(jsonPath("$.places", hasSize(0)));

        add(monday + ",\"confirmed\":true}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings", contains("CLOSED"))).andExpect(jsonPath("$.warningChecked").value(true))
                .andExpect(jsonPath("$.closedDays.days").value("월요일, 1월 1일"))
                .andExpect(jsonPath("$.closedDays.checked").value("2026-12"));
        // 쉬지 않는 날과 날짜를 안 정한 것은 경고하지 않는다
        add("{\"placeId\":%d,\"day\":1}".formatted(place)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings", hasSize(0)));
        add("{\"placeId\":%d}".formatted(place)).andExpect(status().isCreated());
    }

    @Test
    void 비교할_수_없는_휴무일은_글만_주고_2022년_것과_모르는_것은_없다고_준다() throws Exception {
        closed("둘째 월요일", "지어낸 출처");
        String monday = "{\"placeId\":%d,\"day\":3}".formatted(place);
        add(monday).andExpect(status().isCreated()).andExpect(jsonPath("$.closedDays.days").value("둘째 월요일"))
                .andExpect(jsonPath("$.warnings", hasSize(0)));
        closed("월요일", "2022 촬영지 데이터");
        add(monday).andExpect(status().isCreated()).andExpect(jsonPath("$.closedDays").value(nullValue()));
        closed(null, null);
        add(monday).andExpect(status().isCreated()).andExpect(jsonPath("$.closedDays").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"사유지", "통제"})
    void 사유지와_통제는_날짜가_없어도_경고한다(String access) throws Exception {
        mark(place, "있음", access);
        String body = "{\"placeId\":%d".formatted(place);
        add(body + "}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.warnings", contains("RESTRICTED")));
        int id = idOf(add(body + ",\"confirmed\":true}"));
        // 이미 확인했으니 옮길 때 다시 묻지 않는다
        edit(id, "{\"day\":1}").andExpect(status().isOk()).andExpect(jsonPath("$.warningChecked").value(true));
    }

    @Test
    void 쉬는_날로_옮길_때도_확인해야_한다() throws Exception {
        closed("월요일", "지어낸 출처");
        int id = idOf(add("{\"placeId\":%d,\"day\":1}".formatted(place)));
        edit(id, "{\"day\":3,\"memo\":\"지어낸 메모\"}").andExpect(status().isUnprocessableContent());
        detail().andExpect(jsonPath("$.places[0].day").value(1)).andExpect(jsonPath("$.places[0].memo").value(nullValue()));

        edit(id, "{\"day\":3,\"confirmed\":true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.warningChecked").value(true));
        // 날짜를 바꾸지 않으면 묻지 않는다
        edit(id, "{\"day\":3,\"memo\":\"지어낸 메모\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.warningChecked").value(true));
        edit(id, "{\"day\":1}").andExpect(status().isOk()).andExpect(jsonPath("$.warningChecked").value(false));
    }

    @Test
    void 여행의_가는_날을_바꾸면_다시_확인한다() throws Exception {
        closed("월요일", "지어낸 출처");
        int id = idOf(add("{\"placeId\":%d,\"day\":3,\"confirmed\":true}".formatted(place)));
        // 이름만 바꾸면 그대로다
        move("2027-01-30", "2027-02-01");
        detail().andExpect(jsonPath("$.places[0].warningChecked").value(true));
        move("2027-02-06", "2027-02-08");
        detail().andExpect(jsonPath("$.places[0].warnings", contains("CLOSED")))
                .andExpect(jsonPath("$.places[0].warningChecked").value(false));
        edit(id, "{\"confirmed\":true}").andExpect(status().isOk()).andExpect(jsonPath("$.warningChecked").value(true));
        move("2027-02-07", "2027-02-09");
        detail().andExpect(jsonPath("$.places[0].warnings", hasSize(0)));
    }

    @Test
    void 볼_수_없게_된_곳은_휴무일과_경고도_주지_않는다() throws Exception {
        closed("월요일", "지어낸 출처");
        int id = idOf(add("{\"placeId\":%d,\"day\":3,\"confirmed\":true}".formatted(place)));
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);
        detail().andExpect(jsonPath("$.places[0].warnings", hasSize(0)))
                .andExpect(jsonPath("$.places[0].warningChecked").value(false))
                .andExpect(jsonPath("$.places[0].closedDays").value(nullValue()));
        edit(id, "{\"day\":1}").andExpect(status().isOk());
        edit(id, "{\"day\":3}").andExpect(status().isOk());
    }

    private void closed(String days, String source) {
        jdbc.update("UPDATE places SET closed_days = ?, closed_days_source = ?, closed_days_checked = '2026-12' WHERE id = ?",
                days, source, place);
    }

    private void move(String start, String end) throws Exception {
        as(owner, json(patch("/api/trips/" + trip), "{\"title\":\"고친 여행\",\"startDate\":\"%s\",\"endDate\":\"%s\"}"
                .formatted(start, end))).andExpect(status().isOk());
    }

    @Test
    void 참여한_일행만_담고_고치고_뺀다() throws Exception {
        String meal = "{\"name\":\"점심\",\"kind\":\"MEAL\"}";
        int id = idOf(add(meal));
        String url = "/api/trips/" + trip + "/places";
        as(friend, json(post(url), meal)).andExpect(status().isNotFound());
        as(friend, delete(url + "/" + id)).andExpect(status().isNotFound());
        as(friend, json(patch(url + "/" + id), "{\"day\":1}")).andExpect(status().isNotFound());

        // 다른 여행의 일행이어도 그 여행의 주소로 이 여행의 것을 고치거나 뺄 수 없다
        int other = newTrip();
        join(other, friend, "OWNER", "JOINED");
        as(friend, delete("/api/trips/" + other + "/places/" + id)).andExpect(status().isNotFound());
        as(friend, json(patch("/api/trips/" + other + "/places/" + id), "{\"day\":1}")).andExpect(status().isNotFound());
        detail().andExpect(jsonPath("$.places", hasSize(1))).andExpect(jsonPath("$.places[0].day").value(nullValue()));

        join(trip, friend, "MEMBER", "JOINED");
        as(friend, json(post(url), meal)).andExpect(status().isCreated());
        as(friend, json(patch(url + "/" + id), "{\"day\":1}")).andExpect(status().isOk());
        as(friend, delete(url + "/" + id)).andExpect(status().isNoContent());
    }

    @Test
    void 여행이_짧아지면_남는_날의_것은_순서대로_날짜를_안_정한_것이_된다() throws Exception {
        for (String item : new String[] {"처음\",\"day\":null", "사흘째\",\"day\":3", "이틀째\",\"day\":2", "첫날\",\"day\":1"}) {
            add("{\"kind\":\"ETC\",\"name\":\"" + item + "}").andExpect(status().isCreated());
        }
        as(owner, json(patch("/api/trips/" + trip), "{\"title\":\"지어낸 여행\",\"startDate\":\"2027-03-01\"}"))
                .andExpect(status().isOk());

        detail().andExpect(jsonPath("$.places[*].name", contains("첫날", "처음", "이틀째", "사흘째")))
                .andExpect(jsonPath("$.places[*].day", contains(1, null, null, null)))
                .andExpect(jsonPath("$.places[0].date").value("2027-03-01"));
    }

    private int meal(String name, String day) throws Exception {
        return idOf(add("{\"kind\":\"MEAL\",\"name\":\"%s\",\"day\":%s}".formatted(name, day)));
    }

    private ResultActions edit(int id, String body) throws Exception {
        return as(owner, json(patch("/api/trips/" + trip + "/places/" + id), body));
    }

    private void order(String... names) throws Exception {
        detail().andExpect(jsonPath("$.places[*].name", contains(names)));
    }

    private ResultActions add(String body) throws Exception {
        return as(owner, json(post("/api/trips/" + trip + "/places"), body));
    }

    private ResultActions detail() throws Exception {
        return as(owner, get("/api/trips/" + trip)).andExpect(status().isOk());
    }

    private ResultActions as(int user, MockHttpServletRequestBuilder request) throws Exception {
        // 시험은 한 트랜잭션이라, 비우지 않으면 SQL로 바꾸기 전의 장소가 보인다
        entities.clear();
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static int idOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void mark(int placeId, String existence, String access) {
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business) VALUES (?, ?, ?, '모름')",
                placeId, existence, access);
    }

    private int newTrip() {
        return jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-30', 3)"
                + " RETURNING id", Integer.class);
    }

    private void join(int tripId, int user, String role, String status) {
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, now(), gen_random_uuid())", tripId, user, role, status);
    }
}
