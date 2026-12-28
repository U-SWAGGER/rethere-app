package com.rethere.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.user.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 오류 응답의 모양과, 무엇을 먼저 보는지를 통째로 본다. 구조를 옮겨도(#160) 그대로여야 한다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class SettlementErrorTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int owner;
    int stranger;
    int trip;
    int me;
    int expense;

    @BeforeEach
    void 여행과_지출_하나() {
        owner = TestUsers.member(jdbc);
        stranger = TestUsers.member(jdbc);
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-14', 2)"
                + " RETURNING id", Integer.class);
        me = jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, 'OWNER', 'JOINED', now(), gen_random_uuid()) RETURNING id", Integer.class, trip, owner);
        expense = jdbc.queryForObject("INSERT INTO expenses (trip_id, name, amount, created_by) VALUES (?, '점심', 100, ?)"
                + " RETURNING id", Integer.class, trip, me);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"amount":1}                                 | 지출 항목은 1자부터 30자까지다
            {"name":7,"amount":1}                        | 지출 항목은 1자부터 30자까지다
            {"name":"점심","amount":1.5}                  | 금액은 1원부터 999,999,999원까지의 정수다
            {"name":"점심","amount":1,"payerId":"1"}      | 낸 사람은 일행 번호다
            {"name":"점심","amount":1,"payerId":1}        | 낸 사람은 이 여행에서 정산에 넣는 일행이어야 한다
            {"name":"점심","amount":1,"spentOn":"어제"}    | 날짜는 2027-01-14 모양이다
            {"name":"점심","amount":1,"memo":7}           | 메모는 60자까지다
            {"amount":0,"payerId":"1","spentOn":"어제"}   | 지출 항목은 1자부터 30자까지다
            {"name":"점심","amount":1,"payerId":1,"memo":7} | 메모는 60자까지다
            """)
    void 틀린_값은_까닭과_함께_400이다(String body, String detail) throws Exception {
        error(owner, HttpMethod.POST, expenses(), body, 400, "Bad Request", detail);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM expenses", Integer.class)).isOne();
    }

    @Test
    void 고칠_때는_고칠_값_지출_값_낸_사람_순서로_본다() throws Exception {
        String missing = expenses() + "/1";
        String here = expenses() + "/" + expense;
        error(owner, HttpMethod.PATCH, missing, "{}", 400, "Bad Request", "고칠 값이 없다");
        error(owner, HttpMethod.PATCH, missing, "{\"other\":1}", 400, "Bad Request", "고칠 값이 없다");
        error(owner, HttpMethod.PATCH, missing, "{\"amount\":0}", 404, "Not Found", null);
        error(owner, HttpMethod.PATCH, here, "{\"amount\":0,\"payerId\":1}", 400, "Bad Request",
                "금액은 1원부터 999,999,999원까지의 정수다");
        error(owner, HttpMethod.PATCH, here, "{\"payerId\":1}", 400, "Bad Request",
                "낸 사람은 이 여행에서 정산에 넣는 일행이어야 한다");
        error(owner, HttpMethod.DELETE, missing, null, 404, "Not Found", null);
    }

    @Test
    void 일행이_아니면_값이_틀려도_404다() throws Exception {
        error(stranger, HttpMethod.GET, expenses(), null, 404, "Not Found", null);
        error(stranger, HttpMethod.POST, expenses(), "{\"amount\":0}", 404, "Not Found", null);
        error(stranger, HttpMethod.PATCH, expenses() + "/" + expense, "{}", 404, "Not Found", null);
        error(stranger, HttpMethod.DELETE, expenses() + "/" + expense, null, 404, "Not Found", null);
        error(stranger, HttpMethod.GET, settlement(), null, 404, "Not Found", null);
    }

    @Test
    void 읽을_수_없는_글은_일행이_아니어도_400이다() throws Exception {
        for (int user : new int[] {owner, stranger}) {
            error(user, HttpMethod.POST, expenses(), "{", 400, "Bad Request", "Failed to read request");
            error(user, HttpMethod.POST, expenses(), "[]", 400, "Bad Request", "Failed to read request");
        }
    }

    @Test
    void 나눌_수_없으면_까닭과_함께_409다() throws Exception {
        jdbc.update("UPDATE expenses SET payer_id = ? WHERE id = ?", me, expense);
        int other = jdbc.queryForObject("INSERT INTO trip_members (trip_id, name, status) VALUES (?, '지어낸 이름',"
                + " 'NAME_ONLY') RETURNING id", Integer.class, trip);
        jdbc.update("UPDATE trip_members SET in_settlement = false WHERE id = ?", me);
        error(owner, HttpMethod.GET, settlement(), null, 409, "Conflict",
                "정산에 넣지 않는 일행이 낸 지출이 있다. 낸 사람을 고쳐야 한다");
        jdbc.update("UPDATE trip_members SET in_settlement = false WHERE id = ?", other);
        error(owner, HttpMethod.GET, settlement(), null, 409, "Conflict", "정산에 넣는 일행이 없어 나눌 수 없다");
    }

    private void error(int user, HttpMethod method, String url, String body, int status, String title, String detail)
            throws Exception {
        var request = MockMvcRequestBuilders.request(method, url).with(TestUsers.login(user)).with(csrf());
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        mvc.perform(request).andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json("{\"title\":\"%s\",\"status\":%d%s}".formatted(title, status,
                        detail == null ? "" : ",\"detail\":\"" + detail + "\""), JsonCompareMode.STRICT));
    }

    private String expenses() {
        return "/api/trips/" + trip + "/expenses";
    }

    private String settlement() {
        return "/api/trips/" + trip + "/settlement";
    }
}
