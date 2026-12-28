package com.rethere.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.user.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 나누는 계산은 {@link SettlementTest}가 본다. 여기서는 DB에서 무엇을 읽어 무엇을 내보내는지 본다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class SettlementApiTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    int owner;
    int friend;
    int trip;
    /** owner의 일행 번호. */
    int me;

    @BeforeEach
    void 여행_하나() {
        owner = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-14', 2)"
                + " RETURNING id", Integer.class);
        me = join(owner, "OWNER", "JOINED");
    }

    @Test
    void 문서의_예와_같다() throws Exception {
        jdbc.update("UPDATE users SET nickname = '주희' WHERE id = ?", owner);
        int 현우 = nameOnly("현우");
        int 수빈 = nameOnly("수빈");
        int 민지 = nameOnly("민지");
        spend(144_000, me);
        spend(36_000, 현우);
        spend(60_000, 민지);

        see(owner).andExpect(status().isOk()).andExpect(content().json("""
                {"total":240000,"memberCount":4,"perPerson":60000,"missingPayers":0,"me":%1$d,
                 "members":[{"id":%1$d,"name":"주희","status":"JOINED"},{"id":%2$d,"name":"현우","status":"NAME_ONLY"},
                  {"id":%3$d,"name":"수빈","status":"NAME_ONLY"},{"id":%4$d,"name":"민지","status":"NAME_ONLY"}],
                 "transfers":[{"fromId":%2$d,"toId":%1$d,"amount":24000},
                  {"fromId":%3$d,"toId":%1$d,"amount":60000}],
                 "revision":%5$d}"""
                .formatted(me, 현우, 수빈, 민지, revision()), JsonCompareMode.STRICT));
    }

    @Test
    void 남는_원은_낸_사람이_내서_한_사람당_금액과_다를_수_있다() throws Exception {
        nameOnly("가");
        nameOnly("나");
        spend(100, me);
        spend(100, me);

        // 지출마다 33원씩 받는다. 낸 사람은 66원이 아니라 68원을 부담한다
        see(owner).andExpect(jsonPath("$.perPerson").value(66)).andExpect(jsonPath("$.transfers.length()").value(2))
                .andExpect(jsonPath("$.transfers[0].amount").value(66))
                .andExpect(jsonPath("$.transfers[1].amount").value(66));
    }

    @Test
    void 지출이_없으면_0이고_보낼_돈도_없다() throws Exception {
        see(owner).andExpect(status().isOk()).andExpect(content().json("""
                {"total":0,"memberCount":1,"perPerson":0,"missingPayers":0,"me":%1$d,
                 "members":[{"id":%1$d,"name":"지어낸 회원","status":"JOINED"}],"transfers":[],
                 "revision":%2$d}""".formatted(me, revision()),
                JsonCompareMode.STRICT));
    }

    @Test
    void 계산하지_않은_것과_보낼_돈이_없는_것을_구분한다() throws Exception {
        int other = nameOnly("가");
        spend(500, me);
        spend(500, other);
        see(owner).andExpect(jsonPath("$.missingPayers").value(0)).andExpect(jsonPath("$.transfers").isEmpty());

        spend(1000, null);
        see(owner).andExpect(status().isOk()).andExpect(jsonPath("$.missingPayers").value(1))
                .andExpect(jsonPath("$.transfers").isEmpty()).andExpect(jsonPath("$.total").value(2000))
                .andExpect(jsonPath("$.perPerson").value(1000));
    }

    @Test
    void 총액은_int를_넘어도_맞고_지출_API와_같다() throws Exception {
        for (int i = 0; i < 3; i++) {
            spend(999_999_999, me);
        }
        String expenses = mvc.perform(get("/api/trips/" + trip + "/expenses").with(TestUsers.login(owner)))
                .andReturn().getResponse().getContentAsString();

        String settlement = see(owner).andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Number>read(settlement, "$.total").longValue()).isEqualTo(2_999_999_997L)
                .isEqualTo(JsonPath.<Number>read(expenses, "$.total").longValue());
        assertThat(JsonPath.<Number>read(settlement, "$.perPerson").longValue()).isEqualTo(2_999_999_997L);
    }

    @Test
    void 보낼_돈도_int를_넘을_수_있다() throws Exception {
        nameOnly("가");
        for (int i = 0; i < 5; i++) {
            spend(999_999_998, me);
        }

        see(owner).andExpect(status().isOk()).andExpect(jsonPath("$.transfers[0].amount").value(5L * 499_999_999));
    }

    @Test
    void 이름만_적은_사람과_나간_사람은_세고_초대만_받거나_뺀_사람은_세지_않는다() throws Exception {
        int nameOnly = nameOnly("가");
        int left = join(friend, "MEMBER", "LEFT");
        join(TestUsers.member(jdbc), "MEMBER", "INVITED");
        exclude(nameOnly("뺀 사람"));
        // 탈퇴하면 일행의 줄에서 사용자가 빠진다
        jdbc.update("UPDATE trip_members SET user_id = NULL, record_key = NULL WHERE id = ?", left);
        spend(300, me);

        see(owner).andExpect(content().json("""
                {"memberCount":3,"perPerson":100,
                 "members":[{"id":%d,"status":"JOINED"},{"id":%d,"name":"가","status":"NAME_ONLY"},
                  {"id":%d,"name":"탈퇴한 일행","status":"LEFT"}]}""".formatted(me, nameOnly, left)));
    }

    @Test
    void 정산에서_빠져도_참여_중이면_볼_수_있다() throws Exception {
        int excluded = join(friend, "MEMBER", "JOINED");
        exclude(excluded);
        spend(100, me);

        see(friend).andExpect(status().isOk()).andExpect(jsonPath("$.me").value(excluded))
                .andExpect(jsonPath("$.members.length()").value(1)).andExpect(jsonPath("$.members[0].id").value(me));
    }

    @Test
    void 정산할_일행이_없으면_지출이_없을_때만_빈_결과를_준다() throws Exception {
        exclude(me);
        see(owner).andExpect(status().isOk()).andExpect(content().json("""
                {"total":0,"memberCount":0,"perPerson":0,"missingPayers":0,"me":%d,"members":[],"transfers":[],
                 "revision":%d}"""
                .formatted(me, revision()), JsonCompareMode.STRICT));

        spend(100, null);
        see(owner).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("정산에 넣는 일행이 없어 나눌 수 없다"));
    }

    @Test
    void 정산에_넣지_않는_일행이_낸_지출이_있으면_계산하지_않는다() throws Exception {
        int excluded = nameOnly("뺀 사람");
        spend(100, excluded);
        spend(100, null);
        exclude(excluded);

        see(owner).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("정산에 넣지 않는 일행이 낸 지출이 있다. 낸 사람을 고쳐야 한다"));
    }

    @Test
    void 다른_여행의_지출과_일행은_섞이지_않는다() throws Exception {
        int mine = trip;
        int mineMember = me;
        여행_하나();
        spend(100, me);

        mvc.perform(get("/api/trips/" + mine + "/settlement").with(TestUsers.login(
                jdbc.queryForObject("SELECT user_id FROM trip_members WHERE id = ?", Integer.class, mineMember))))
                .andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.memberCount").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"INVITED", "LEFT"})
    void 참여하지_않은_일행은_볼_수_없다(String status) throws Exception {
        join(friend, "MEMBER", status);

        see(friend).andExpect(status().isNotFound());
    }

    @Test
    void 일행이_아니면_친구여도_관리자여도_볼_수_없다() throws Exception {
        jdbc.update("INSERT INTO friendships (requester_id, receiver_id, requested_at, accepted_at)"
                + " VALUES (?, ?, now(), now())", owner, friend);

        see(friend).andExpect(status().isNotFound());
        see(TestUsers.admin(jdbc)).andExpect(status().isNotFound());
        see(TestUsers.notJoined(jdbc)).andExpect(status().isForbidden());
        mvc.perform(get(url())).andExpect(status().isUnauthorized());
    }

    @Test
    void 지운_여행은_만든_사람도_볼_수_없다() throws Exception {
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);

        see(owner).andExpect(status().isNotFound());
    }

    /** 시험이 트랜잭션 하나로 묶이면 격리 수준이 무시된다. 진짜로 저장하고 끝나면 지운다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 읽는_도중에_저장된_일행과_지출은_섞이지_않는다() throws Exception {
        try {
            spend(100, me);
            // 지출 표를 잠가서, 일행을 읽은 뒤 지출을 읽는 곳에서 멈춘다. 그사이에 새 일행과 그 사람이 낸 지출이 저장된다
            ExpenseTest.during(transactions, jdbc, () -> {
                jdbc.execute("LOCK TABLE expenses IN ACCESS EXCLUSIVE MODE");
                spend(50, nameOnly("늦게 온 사람"));
            }, () -> see(owner).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(100))
                    .andExpect(jsonPath("$.memberCount").value(1)), () -> { });

            see(owner).andExpect(jsonPath("$.total").value(150)).andExpect(jsonPath("$.memberCount").value(2));
        } finally {
            jdbc.update("DELETE FROM trips WHERE id = ?", trip);
            jdbc.update("DELETE FROM users WHERE id IN (?, ?)", owner, friend);
        }
    }

    private int revision() {
        return jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Integer.class, trip);
    }

    private ResultActions see(int user) throws Exception {
        return mvc.perform(get(url()).with(TestUsers.login(user)));
    }

    private String url() {
        return "/api/trips/" + trip + "/settlement";
    }

    private int join(int user, String role, String status) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, now(), gen_random_uuid()) RETURNING id", Integer.class, trip, user, role,
                status);
    }

    private int nameOnly(String name) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, name, status) VALUES (?, ?, 'NAME_ONLY')"
                + " RETURNING id", Integer.class, trip, name);
    }

    private void exclude(int member) {
        jdbc.update("UPDATE trip_members SET in_settlement = false WHERE id = ?", member);
    }

    /** API가 막는 값도 넣어 보려고 바로 저장한다. */
    private void spend(int amount, Integer payer) {
        jdbc.update("INSERT INTO expenses (trip_id, name, amount, payer_id, created_by) VALUES (?, '지출', ?, ?, ?)",
                trip, amount, payer, me);
    }
}
