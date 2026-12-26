package com.rethere.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.trip.TripLock;
import com.rethere.user.TestUsers;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 송금 확인. 만든 사람(receiver)이 300원을 내서, 일행(sender)과 이름만 적은 사람(nameOnly)이 100원씩 보낸다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class SettlementCheckTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    TripLock lock;

    int trip;
    int ownerUser;
    int senderUser;
    /** 아래는 모두 일행 번호다. */
    int receiver;
    int sender;
    int nameOnly;
    int expense;

    @BeforeEach
    void 여행_하나() {
        ownerUser = TestUsers.member(jdbc);
        senderUser = TestUsers.member(jdbc);
        trip = newTrip();
        receiver = join(trip, ownerUser, "OWNER", "JOINED");
        sender = join(trip, senderUser, "MEMBER", "JOINED");
        nameOnly = nameOnly(trip, "가");
        expense = spend(300, receiver);
    }

    @Test
    void 보낸_사람과_받은_사람이_따로_누르고_본인_것만_되돌린다() throws Exception {
        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk())
                .andExpect(jsonPath(transfer(sender) + ".sent").value(true))
                .andExpect(jsonPath(transfer(sender) + ".received").value(false))
                .andExpect(jsonPath(transfer(sender) + ".done").value(false));

        // 받은 사람이 눌러야 끝난다
        press(ownerUser, sender, receiver, "RECEIVED").andExpect(status().isOk())
                .andExpect(jsonPath(transfer(sender) + ".sent").value(true))
                .andExpect(jsonPath(transfer(sender) + ".done").value(true));

        undo(ownerUser, sender, receiver, "RECEIVED").andExpect(status().isOk())
                .andExpect(jsonPath(transfer(sender) + ".sent").value(true))
                .andExpect(jsonPath(transfer(sender) + ".received").value(false))
                .andExpect(jsonPath(transfer(sender) + ".done").value(false));
        undo(senderUser, sender, receiver, "SENT").andExpect(jsonPath(transfer(sender) + ".sent").value(false));
        assertThat(count()).isZero();
    }

    @Test
    void 보냈다고_누르지_않아도_받은_사람이_누르면_끝난다() throws Exception {
        press(ownerUser, sender, receiver, "RECEIVED").andExpect(jsonPath(transfer(sender) + ".done").value(true))
                .andExpect(jsonPath("$.state").value("IN_PROGRESS"));
        // 이름만 적은 사람은 누를 수 없어서 받은 사람이 눌러 끝낸다
        press(ownerUser, nameOnly, receiver, "RECEIVED").andExpect(jsonPath(transfer(nameOnly) + ".done").value(true))
                .andExpect(jsonPath("$.state").value("DONE"));
    }

    @Test
    void 다른_사람_대신_누르거나_되돌릴_수_없다() throws Exception {
        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk());

        // 만든 사람이자 받을 사람이어도 "송금 완료"는 누를 수 없다
        press(ownerUser, nameOnly, receiver, "SENT").andExpect(status().isForbidden());
        press(senderUser, sender, receiver, "RECEIVED").andExpect(status().isForbidden());
        press(senderUser, nameOnly, receiver, "SENT").andExpect(status().isForbidden());
        press(senderUser, nameOnly, receiver, "RECEIVED").andExpect(status().isForbidden());
        undo(ownerUser, sender, receiver, "SENT").andExpect(status().isForbidden());
        assertThat(count()).isOne();
    }

    @Test
    void 참여한_일행이_아니면_누를_수_없다() throws Exception {
        int invited = TestUsers.member(jdbc);
        int left = TestUsers.member(jdbc);
        int invitedMember = join(trip, invited, "MEMBER", "INVITED");
        int leftMember = join(trip, left, "MEMBER", "LEFT");

        press(invited, invitedMember, receiver, "SENT").andExpect(status().isNotFound());
        press(left, leftMember, receiver, "SENT").andExpect(status().isNotFound());
        undo(left, leftMember, receiver, "SENT").andExpect(status().isNotFound());
        press(TestUsers.admin(jdbc), sender, receiver, "SENT").andExpect(status().isNotFound());
        press(TestUsers.notJoined(jdbc), sender, receiver, "SENT").andExpect(status().isForbidden());
        mvc.perform(putBody(body(sender, receiver, "SENT", 100, revision())).with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(putBody(body(sender, receiver, "SENT", 100, revision())).with(TestUsers.login(senderUser)))
                .andExpect(status().isForbidden());
        mvc.perform(delete(query(sender, receiver, "SENT", revision())).with(TestUsers.login(senderUser)))
                .andExpect(status().isForbidden());

        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        press(senderUser, sender, receiver, "SENT").andExpect(status().isNotFound());
        assertThat(count()).isZero();
    }

    @Test
    void 화면에서_본_것이_지금과_다르면_저장하지_않는다() throws Exception {
        long now = revision();
        int other = join(newTrip(), TestUsers.member(jdbc), "OWNER", "JOINED");

        send(senderUser, body(sender, receiver, "SENT", 99, now)).andExpect(status().isConflict());
        send(senderUser, body(sender, receiver, "SENT", 100, now - 1)).andExpect(status().isConflict());
        send(senderUser, body(sender, receiver, "SENT", 100, now + 1)).andExpect(status().isConflict());
        send(senderUser, body(sender, nameOnly, "SENT", 100, now)).andExpect(status().isConflict());
        send(senderUser, body(sender, other, "SENT", 100, now)).andExpect(status().isConflict());
        send(ownerUser, body(receiver, sender, "SENT", 100, now)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("정산이 바뀌었다. 다시 불러와서 확인해야 한다"));
        assertThat(count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{'fromId':F,'toId':T,'type':'SENT','amount':100}",
            "{'fromId':F,'toId':T,'type':'SENT','amount':'100','revision':R}",
            "{'fromId':F,'toId':T,'type':'SENT','amount':100.5,'revision':R}",
            "{'fromId':F,'toId':T,'type':'sent','amount':100,'revision':R}",
            "{'fromId':F,'toId':T,'type':0,'amount':100,'revision':R}",
            "{'fromId':null,'toId':T,'type':'SENT','amount':100,'revision':R}"})
    void 모양이_다른_요청은_거절한다(String body) throws Exception {
        send(senderUser, body.replace('\'', '"').replace("F", "" + sender).replace(":T", ":" + receiver)
                .replace("R}", revision() + "}")).andExpect(status().isBadRequest());
        assertThat(count()).isZero();
    }

    @Test
    void 되돌리기의_모양도_확인한다() throws Exception {
        as(senderUser, delete(query(sender, receiver, "sent", revision()))).andExpect(status().isBadRequest());
        as(senderUser, delete(url() + "/checks?fromId=" + sender + "&toId=" + receiver + "&type=SENT"))
                .andExpect(status().isBadRequest());
        as(senderUser, delete(url() + "/checks?fromId=a&toId=1&type=SENT&revision=1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 같은_요청을_또_보내도_괜찮다() throws Exception {
        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk());
        jdbc.update("UPDATE settlement_checks SET checked_at = '2020-01-01'");
        Map<String, Object> before = jdbc.queryForMap("SELECT * FROM settlement_checks");

        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk())
                .andExpect(jsonPath(transfer(sender) + ".sent").value(true));
        assertThat(jdbc.queryForMap("SELECT * FROM settlement_checks")).isEqualTo(before);

        undo(senderUser, sender, receiver, "SENT").andExpect(status().isOk());
        undo(senderUser, sender, receiver, "SENT").andExpect(status().isOk());
        assertThat(count()).isZero();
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
    void 정산이_바뀌면_처음으로_돌아와도_확인이_풀린다(String change) throws Exception {
        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk());
        press(ownerUser, sender, receiver, "RECEIVED").andExpect(status().isOk());

        jdbc.execute(change);

        String body = see(senderUser).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Object>>read(body, "$.transfers[?(@.sent == true || @.received == true || @.done == true)]")).isEmpty();
        // 예전에 누른 사실은 남는다
        assertThat(JsonPath.<List<Integer>>read(body, "$.previousChecks[*].amount")).containsExactly(100, 100);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UPDATE expenses SET name = '새 이름', memo = '메모', spent_on = '2027-01-14'",
            "UPDATE expenses SET amount = 300, payer_id = payer_id", "UPDATE users SET nickname = '새 이름'",
            "UPDATE trips SET title = '새 제목'", "DELETE FROM expenses WHERE id = 1",
            "UPDATE trip_members SET status = 'LEFT' WHERE role = 'MEMBER' AND status = 'JOINED'",
            "UPDATE trip_members SET status = 'LEFT', user_id = NULL, record_key = NULL"
                    + " WHERE role = 'MEMBER' AND status = 'JOINED'"})
    void 금액에_영향이_없으면_확인이_그대로다(String change) throws Exception {
        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk());
        long before = revision();

        jdbc.execute(change);

        assertThat(revision()).isEqualTo(before);
        see(ownerUser).andExpect(jsonPath(transfer(sender) + ".sent").value(true))
                .andExpect(jsonPath("$.previousChecks").isEmpty());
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

    @ParameterizedTest
    // 보낼 사람의 상태, 받을 사람의 상태, 눌러 둔 것, 끝났는지, 전체 상태
    @CsvSource({"JOINED, JOINED, SENT, false, IN_PROGRESS", "JOINED, JOINED, RECEIVED, true, DONE",
            "JOINED, LEFT, SENT, true, DONE", "JOINED, LEFT, , false, IN_PROGRESS",
            "LEFT, JOINED, SENT, false, IN_PROGRESS", "LEFT, JOINED, RECEIVED, true, DONE",
            "LEFT, LEFT, , false, UNCHECKABLE_LEFT", "LEFT, LEFT, SENT, true, DONE", "LEFT, LEFT, RECEIVED, true, DONE"})
    void 누를_수_없는_사람이_있으면_상대가_누른_것으로_끝난다(String from, String to, String type, boolean done,
            String state) throws Exception {
        // 보는 사람은 따로 두고, 보낼 사람과 받을 사람만 남긴다
        int viewer = TestUsers.member(jdbc);
        exclude(join(trip, viewer, "MEMBER", "JOINED"));
        exclude(nameOnly);
        jdbc.update("UPDATE trip_members SET role = 'MEMBER' WHERE trip_id = ?", trip);
        if (type != null) {
            jdbc.update("INSERT INTO settlement_checks (trip_id, from_id, to_id, type, amount, revision)"
                    + " VALUES (?, ?, ?, ?, 150, ?)", trip, sender, receiver, type, revision());
        }
        jdbc.update("UPDATE trip_members SET status = ? WHERE id = ?", from, sender);
        jdbc.update("UPDATE trip_members SET status = ? WHERE id = ?", to, receiver);

        see(viewer).andExpect(jsonPath("$.transfers.length()").value(1))
                .andExpect(jsonPath("$.transfers[0].done").value(done)).andExpect(jsonPath("$.state").value(state))
                .andExpect(jsonPath("$.transfers[0].checkable").value(from.equals("JOINED") || to.equals("JOINED")));
    }

    @Test
    void 받을_사람이_나가면_끝나고_다시_참여하면_풀린다() throws Exception {
        press(senderUser, sender, receiver, "SENT").andExpect(jsonPath(transfer(sender) + ".done").value(false));

        jdbc.update("UPDATE trip_members SET status = 'LEFT', role = 'MEMBER' WHERE id = ?", receiver);
        see(senderUser).andExpect(jsonPath(transfer(sender) + ".done").value(true));

        jdbc.update("UPDATE trip_members SET status = 'JOINED' WHERE id = ?", receiver);
        see(senderUser).andExpect(jsonPath(transfer(sender) + ".done").value(false));
    }

    @Test
    void 낸_사람이_비어_있으면_누를_수_없고_예전_확인만_보인다() throws Exception {
        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk());
        spend(30, null);

        see(senderUser).andExpect(jsonPath("$.state").value("MISSING_PAYERS"))
                .andExpect(jsonPath("$.previousChecks.length()").value(1));
        press(senderUser, sender, receiver, "SENT").andExpect(status().isConflict());
        undo(senderUser, sender, receiver, "SENT").andExpect(status().isOk())
                .andExpect(jsonPath("$.previousChecks").isEmpty());
    }

    @Test
    void 풀린_확인은_상대가_사라져도_보이고_본인이_지우거나_다시_누르면_없어진다() throws Exception {
        jdbc.update("UPDATE users SET nickname = '현우' WHERE id = ?", senderUser);
        jdbc.update("UPDATE users SET nickname = '주희' WHERE id = ?", ownerUser);
        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk());
        press(ownerUser, nameOnly, receiver, "RECEIVED").andExpect(status().isOk());

        // 정산에서 빼면 송금 목록과 일행 목록에서 모두 사라진다
        exclude(nameOnly);

        see(senderUser).andExpect(jsonPath("$.transfers.length()").value(1))
                .andExpect(jsonPath("$.transfers[0].amount").value(150))
                .andExpect(jsonPath("$.previousChecks.length()").value(2))
                .andExpect(jsonPath("$.previousChecks[?(@.fromId == " + sender + " && @.fromName == '현우'"
                        + " && @.toName == '주희' && @.type == 'SENT' && @.amount == 100)].checkedAt").exists())
                .andExpect(jsonPath("$.previousChecks[?(@.fromId == " + nameOnly + " && @.fromName == '가'"
                        + " && @.type == 'RECEIVED')]").exists());

        send(senderUser, body(sender, receiver, "SENT", 150, revision())).andExpect(status().isOk())
                .andExpect(jsonPath("$.previousChecks.length()").value(1));
        undo(ownerUser, nameOnly, receiver, "RECEIVED").andExpect(jsonPath("$.previousChecks").isEmpty())
                .andExpect(jsonPath("$.transfers[0].sent").value(true));
    }

    @Test
    void 예전에_보낸_확인과_새로_받은_확인은_섞이지_않는다() throws Exception {
        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk());
        jdbc.update("UPDATE expenses SET amount = 600");

        send(ownerUser, body(sender, receiver, "RECEIVED", 200, revision())).andExpect(status().isOk())
                .andExpect(jsonPath(transfer(sender) + ".sent").value(false))
                .andExpect(jsonPath(transfer(sender) + ".received").value(true))
                .andExpect(jsonPath("$.previousChecks.length()").value(1))
                .andExpect(jsonPath("$.previousChecks[0].type").value("SENT"))
                .andExpect(jsonPath("$.previousChecks[0].amount").value(100));

        // 새 금액으로 다시 누르면 예전 금액은 없어지고, 되돌려도 돌아오지 않는다
        send(senderUser, body(sender, receiver, "SENT", 200, revision())).andExpect(jsonPath("$.previousChecks").isEmpty());
        undo(senderUser, sender, receiver, "SENT").andExpect(jsonPath("$.previousChecks").isEmpty())
                .andExpect(jsonPath(transfer(sender) + ".received").value(true));
    }

    @Test
    void 옛_화면에서_되돌려도_새로_누른_확인은_남는다() throws Exception {
        long old = revision();
        jdbc.update("UPDATE expenses SET amount = 600");
        send(senderUser, body(sender, receiver, "SENT", 200, revision())).andExpect(status().isOk());

        as(senderUser, delete(query(sender, receiver, "SENT", old))).andExpect(status().isConflict());

        assertThat(count()).isOne();
    }

    @Test
    void 금액은_int를_넘어도_된다() throws Exception {
        exclude(nameOnly);
        for (int i = 0; i < 5; i++) {
            spend(999_999_998, receiver);
        }
        long amount = 5L * 499_999_999 + 150;

        send(senderUser, body(sender, receiver, "SENT", amount, revision())).andExpect(status().isOk())
                .andExpect(jsonPath("$.transfers[0].amount").value(amount))
                .andExpect(jsonPath("$.transfers[0].sent").value(true));
    }

    @Test
    void DB도_다른_여행의_일행과_잘못된_값을_막는다() {
        int other = join(newTrip(), TestUsers.member(jdbc), "OWNER", "JOINED");
        String insert = "INSERT INTO settlement_checks (trip_id, from_id, to_id, type, amount, revision) VALUES ";
        for (String values : List.of("(%d, %d, %d, 'SENT', 1, 1)".formatted(trip, sender, other),
                "(%d, %d, %d, 'SENT', 1, 1)".formatted(trip, other, receiver),
                "(%d, %d, %d, 'SENT', 1, 1)".formatted(trip, sender, sender),
                "(%d, %d, %d, 'SENT', 0, 1)".formatted(trip, sender, receiver),
                "(%d, %d, %d, 'PAID', 1, 1)".formatted(trip, sender, receiver))) {
            jdbc.execute("SAVEPOINT s");
            assertThatThrownBy(() -> jdbc.update(insert + values)).as(values)
                    .isInstanceOf(DataIntegrityViolationException.class);
            jdbc.execute("ROLLBACK TO SAVEPOINT s");
        }
    }

    @Test
    void 여행을_완전히_지우면_지출과_일행과_확인이_모두_지워진다() throws Exception {
        press(senderUser, sender, receiver, "SENT").andExpect(status().isOk());

        assertThat(jdbc.update("DELETE FROM trips WHERE id = ?", trip)).isOne();

        assertThat(count()).isZero();
        assertThat(jdbc.queryForObject("SELECT (SELECT count(*) FROM expenses) + (SELECT count(*) FROM trip_members)",
                Integer.class)).isZero();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 트랜잭션_없이_여행을_잠글_수_없다() {
        try {
            assertThatThrownBy(() -> lock.requireMember(trip)).isInstanceOf(IllegalTransactionStateException.class);
        } finally {
            clean();
        }
    }

    /** 시험이 트랜잭션 하나로 묶이면 잠금이 보이지 않는다. 진짜로 저장하고 끝나면 지운다. */
    @ParameterizedTest
    // 트리거가 여행의 줄을 잠그므로, 정산을 바꾸는 쪽이 여행을 먼저 잠그지 않아도 기다린다
    @CsvSource({"지출, 409", "정산에서 빼기, 409", "이름 이어 주기, 409", "내보내기, 404", "여행 지우기, 404",
            "여행 완전히 지우기, 404"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 기다리는_사이에_바뀌면_누른_것을_저장하지_않는다(String change, int expected) throws Exception {
        try {
            String request = body(sender, receiver, "SENT", 100, revision());
            ExpenseTest.during(transactions, jdbc, () -> {
                switch (change) {
                    case "지출" -> jdbc.update("UPDATE expenses SET amount = 600 WHERE id = ?", expense);
                    case "정산에서 빼기" -> exclude(nameOnly);
                    case "이름 이어 주기" -> {
                        holdTrip();
                        jdbc.queryForList("SELECT id FROM trip_members WHERE trip_id = ? ORDER BY id FOR UPDATE", trip);
                        jdbc.update("UPDATE expenses SET payer_id = ? WHERE payer_id = ?", sender, nameOnly);
                        jdbc.update("DELETE FROM trip_members WHERE id = ?", nameOnly);
                    }
                    case "내보내기" -> {
                        holdTrip();
                        jdbc.update("UPDATE trip_members SET status = 'LEFT' WHERE id = ?", sender);
                    }
                    case "여행 지우기" -> jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
                    default -> jdbc.update("DELETE FROM trips WHERE id = ?", trip);
                }
            }, () -> send(senderUser, request).andExpect(status().is(expected)), () -> { });

            assertThat(count()).isZero();
        } finally {
            clean();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 누르는_도중에_고친_지출은_기다렸다가_확인을_푼다() throws Exception {
        try {
            long before = revision();
            ExpenseTest.during(transactions, jdbc, () -> {
                holdTrip();
                jdbc.update("INSERT INTO settlement_checks (trip_id, from_id, to_id, type, amount, revision)"
                        + " VALUES (?, ?, ?, 'SENT', 100, ?)", trip, sender, receiver, before);
            }, () -> as(ownerUser, patch("/api/trips/" + trip + "/expenses/" + expense)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":600}")).andExpect(status().isOk()),
                    () -> { });

            see(senderUser).andExpect(jsonPath(transfer(sender) + ".sent").value(false))
                    .andExpect(jsonPath(transfer(sender) + ".amount").value(200))
                    .andExpect(jsonPath("$.previousChecks[0].amount").value(100));
        } finally {
            clean();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUT", "DELETE"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 여행의_줄을_일행과_확인보다_먼저_잠근다(String method) throws Exception {
        try {
            press(senderUser, sender, receiver, "SENT").andExpect(status().isOk());

            ExpenseTest.during(transactions, jdbc, this::holdTrip,
                    () -> (method.equals("PUT") ? press(senderUser, sender, receiver, "SENT")
                            : undo(senderUser, sender, receiver, "SENT")).andExpect(status().isOk()),
                    () -> {
                        jdbc.queryForList("SELECT id FROM trip_members WHERE trip_id = ? FOR UPDATE NOWAIT", trip);
                        jdbc.queryForList("SELECT * FROM settlement_checks WHERE trip_id = ? FOR UPDATE NOWAIT", trip);
                    });

            assertThat(count()).isEqualTo(method.equals("PUT") ? 1 : 0);
        } finally {
            clean();
        }
    }

    private void holdTrip() {
        jdbc.queryForList("SELECT id FROM trips WHERE id = ? FOR NO KEY UPDATE", trip);
    }

    private void clean() {
        jdbc.update("DELETE FROM trips WHERE id = ?", trip);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", ownerUser, senderUser);
    }

    /** 지금 버전으로 100원을 누른다. */
    private ResultActions press(int user, int from, int to, String type) throws Exception {
        return send(user, body(from, to, type, 100, revision()));
    }

    private ResultActions undo(int user, int from, int to, String type) throws Exception {
        return as(user, delete(query(from, to, type, revision())));
    }

    private ResultActions send(int user, String body) throws Exception {
        return as(user, putBody(body));
    }

    private ResultActions see(int user) throws Exception {
        return as(user, get(url()));
    }

    private ResultActions as(int user, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()));
    }

    private MockHttpServletRequestBuilder putBody(String body) {
        return put(url() + "/checks").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String body(int from, int to, String type, long amount, long revision) {
        return "{\"fromId\":%d,\"toId\":%d,\"type\":\"%s\",\"amount\":%d,\"revision\":%d}"
                .formatted(from, to, type, amount, revision);
    }

    private String query(int from, int to, String type, long revision) {
        return url() + "/checks?fromId=%d&toId=%d&type=%s&revision=%d".formatted(from, to, type, revision);
    }

    private static String transfer(int from) {
        return "$.transfers[?(@.fromId == " + from + ")]";
    }

    private String url() {
        return "/api/trips/" + trip + "/settlement";
    }

    private int memberCount() throws Exception {
        return JsonPath.read(see(ownerUser).andReturn().getResponse().getContentAsString(), "$.memberCount");
    }

    private long revision() {
        return jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Long.class, trip);
    }

    private int count() {
        return jdbc.queryForObject("SELECT count(*) FROM settlement_checks", Integer.class);
    }

    private int newTrip() {
        return jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-14', 2)"
                + " RETURNING id", Integer.class);
    }

    private int join(int trip, int user, String role, String status) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, now(), gen_random_uuid()) RETURNING id", Integer.class, trip, user, role,
                status);
    }

    private int nameOnly(int trip, String name) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, name, status) VALUES (?, ?, 'NAME_ONLY')"
                + " RETURNING id", Integer.class, trip, name);
    }

    private void exclude(int member) {
        jdbc.update("UPDATE trip_members SET in_settlement = false WHERE id = ?", member);
    }

    private int spend(int amount, Integer payer) {
        return jdbc.queryForObject("INSERT INTO expenses (trip_id, name, amount, payer_id, created_by)"
                + " VALUES (?, '지출', ?, ?, ?) RETURNING id", Integer.class, trip, amount, payer, receiver);
    }
}
