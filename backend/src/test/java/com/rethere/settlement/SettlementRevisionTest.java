package com.rethere.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.user.TestUsers;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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

/** 정산 버전. 정산 결과가 달라질 수 있는 것이 바뀔 때만 DB의 트리거가 올린다 (docs/18). 만든 사람이 300원을 냈다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class SettlementRevisionTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int owner;
    int trip;

    @BeforeEach
    void 여행_하나() {
        owner = TestUsers.member(jdbc);
        trip = newTrip();
        int payer = join(owner, "OWNER");
        join(TestUsers.member(jdbc), "MEMBER");
        jdbc.update("INSERT INTO trip_members (trip_id, name, status) VALUES (?, '가', 'NAME_ONLY')", trip);
        jdbc.update("INSERT INTO expenses (trip_id, name, amount, payer_id, created_by) VALUES (?, '지출', 300, ?, ?)",
                trip, payer, payer);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UPDATE expenses SET amount = 600", "UPDATE expenses SET payer_id = NULL",
            "UPDATE expenses SET amount = 600; UPDATE expenses SET amount = 300",
            "UPDATE expenses SET payer_id = NULL; UPDATE expenses SET payer_id = created_by",
            "DELETE FROM expenses",
            "INSERT INTO expenses (trip_id, name, amount, payer_id, created_by) SELECT trip_id, '새 지출', 30, id, id"
                    + " FROM trip_members WHERE role = 'OWNER'",
            "INSERT INTO trip_members (trip_id, name, status) SELECT id, '나', 'NAME_ONLY' FROM trips",
            "UPDATE trip_members SET in_settlement = false WHERE status = 'NAME_ONLY'",
            "UPDATE trip_members SET in_settlement = false WHERE status = 'NAME_ONLY';"
                    + " UPDATE trip_members SET in_settlement = true WHERE status = 'NAME_ONLY'"})
    void 정산이_바뀌면_처음_금액으로_돌아와도_버전이_오른다(String change) throws Exception {
        long before = revision();

        jdbc.execute(change);

        assertThat(revision()).isGreaterThan(before);
        see().andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(revision()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"UPDATE expenses SET name = '새 이름', memo = '메모', spent_on = '2027-01-14'",
            "UPDATE expenses SET amount = 300, payer_id = payer_id", "UPDATE users SET nickname = '새 이름'",
            "UPDATE trips SET title = '새 제목'", "DELETE FROM expenses WHERE id = 1",
            "UPDATE trip_members SET status = 'LEFT' WHERE role = 'MEMBER' AND status = 'JOINED'",
            "UPDATE trip_members SET status = 'LEFT', user_id = NULL, record_key = NULL"
                    + " WHERE role = 'MEMBER' AND status = 'JOINED'"})
    void 금액에_영향이_없으면_버전이_그대로다(String change) {
        long before = revision();

        jdbc.execute(change);

        assertThat(revision()).isEqualTo(before);
    }

    /** 조건이 Java(ExpenseController.IN_SETTLEMENT)와 V11의 트리거에 따로 있다. 하나만 고치면 여기서 걸린다. */
    @Test
    void 정산_인원이_달라질_때만_버전이_오른다() throws Exception {
        jdbc.update("DELETE FROM expenses");
        List<String> states = List.of("INVITED,true", "INVITED,false", "JOINED,true", "JOINED,false", "LEFT,true",
                "LEFT,false");
        for (String from : states) {
            for (String to : states) {
                int user = TestUsers.member(jdbc);
                long start = revision();
                int people = memberCount();
                jdbc.update("INSERT INTO trip_members (trip_id, user_id, status, in_settlement, joined_at, record_key)"
                        + " VALUES (?, ?, split_part(?, ',', 1), split_part(?, ',', 2)::boolean, now(),"
                        + " gen_random_uuid())", trip, user, from, from);
                assertThat(revision() - start).as("더함 " + from).isEqualTo(memberCount() - people);

                start = revision();
                people = memberCount();
                jdbc.update("UPDATE trip_members SET status = split_part(?, ',', 1),"
                        + " in_settlement = split_part(?, ',', 2)::boolean WHERE user_id = ?", to, to, user);
                assertThat(revision() - start).as(from + " → " + to).isEqualTo(Math.abs(memberCount() - people));

                start = revision();
                people = memberCount();
                jdbc.update("DELETE FROM trip_members WHERE user_id = ?", user);
                assertThat(revision() - start).as("지움 " + to).isEqualTo(people - memberCount());
            }
        }
    }

    @Test
    void 지출을_다른_여행으로_옮기면_두_여행의_버전이_모두_오른다() {
        int other = newTrip();
        long before = revision();

        jdbc.update("UPDATE expenses SET trip_id = ?", other);

        assertThat(revision()).isEqualTo(before + 1);
        assertThat(jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Long.class, other))
                .isEqualTo(1);
    }

    @Test
    void 여행을_완전히_지우면_지출과_일행이_모두_지워진다() {
        assertThat(jdbc.update("DELETE FROM trips WHERE id = ?", trip)).isOne();

        assertThat(jdbc.queryForObject("SELECT (SELECT count(*) FROM expenses) + (SELECT count(*) FROM trip_members)",
                Integer.class)).isZero();
    }

    private ResultActions see() throws Exception {
        return mvc.perform(get("/api/trips/" + trip + "/settlement").with(TestUsers.login(owner)));
    }

    private int memberCount() throws Exception {
        return JsonPath.read(see().andReturn().getResponse().getContentAsString(), "$.memberCount");
    }

    private long revision() {
        return jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Long.class, trip);
    }

    private int newTrip() {
        return jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-14', 2)"
                + " RETURNING id", Integer.class);
    }

    private int join(int user, String role) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, 'JOINED', now(), gen_random_uuid()) RETURNING id", Integer.class, trip, user, role);
    }
}
