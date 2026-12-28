package com.rethere.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.settlement.domain.model.Settlement;
import com.rethere.user.TestUsers;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class ExpenseTest {

    private static final String LUNCH = "{\"name\":\"점심\",\"amount\":12000}";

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
        trip = newTrip();
        me = join(trip, owner, "OWNER", "JOINED");
    }

    @Test
    void 항목과_금액만_적어도_저장된다() throws Exception {
        int id = add("{\"name\":\"  점심 \",\"amount\":12000}");

        as(owner, get(url())).andExpect(status().isOk()).andExpect(content().json("""
                {"revision":%d,"total":12000,"items":[{"id":%d,"name":"점심","amount":12000,
                 "payerId":null,"payerName":null,"spentOn":null,"memo":null}]}""".formatted(revision(), id),
                JsonCompareMode.STRICT));
        assertThat(row(id)).containsEntry("trip_id", trip).containsEntry("created_by", me)
                .doesNotContainEntry("updated_at", null);
    }

    @Test
    void 모두_적고_나중에_적은_것부터_보고_총액은_int를_넘어도_맞다() throws Exception {
        send(HttpMethod.POST, url(), full(me)).andExpect(status().isCreated()).andExpect(content().json("""
                {"name":"숙소","amount":999999999,"payerId":%d,"payerName":"지어낸 회원",
                 "spentOn":"2026-12-01","memo":"조식 포함"}""".formatted(me)));
        add(full(me));
        int last = add(full(me));

        String body = body(owner);
        assertThat(JsonPath.<Number>read(body, "$.total").longValue()).isEqualTo(2_999_999_997L);
        List<Integer> ids = JsonPath.read(body, "$.items[*].id");
        assertThat(ids).hasSize(3).startsWith(last).isSortedAccordingTo((a, b) -> b - a);
    }

    @Test
    void 지출이_없으면_총액은_0이다() throws Exception {
        as(owner, get(url())).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void 버전이_정산과_같고_금액이나_낸_사람이_바뀌면_오른다() throws Exception {
        int id = add(LUNCH);
        int before = JsonPath.read(body(owner), "$.revision");
        as(owner, get("/api/trips/" + trip + "/settlement")).andExpect(jsonPath("$.revision").value(before));

        change(id, "{\"amount\":13000}").andExpect(status().isOk());

        assertThat(JsonPath.<Integer>read(body(owner), "$.revision")).isEqualTo(before + 1);
        as(owner, get("/api/trips/" + trip + "/settlement")).andExpect(jsonPath("$.revision").value(before + 1));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 읽는_도중에_저장된_지출이_옛_버전과_함께_나오지_않는다() throws Exception {
        try {
            int before = JsonPath.read(body(owner), "$.revision");
            // 지출 표를 잠가서, 버전을 읽은 뒤 목록을 읽는 곳에서 멈춘다. 그사이에 지출을 저장한다
            during(transactions, jdbc, () -> {
                jdbc.execute("LOCK TABLE expenses IN ACCESS EXCLUSIVE MODE");
                jdbc.update("INSERT INTO expenses (trip_id, name, amount, created_by) VALUES (?, '점심', 100, ?)", trip, me);
            }, () -> as(owner, get(url())).andExpect(jsonPath("$.revision").value(before))
                    .andExpect(jsonPath("$.items").isEmpty()), () -> { });

            as(owner, get(url())).andExpect(jsonPath("$.revision").value(before + 1))
                    .andExpect(jsonPath("$.items.length()").value(1));
        } finally {
            clean();
        }
    }

    @Test
    void 보낸_값만_고치고_null을_보내면_비운다() throws Exception {
        int id = add(full(me));
        jdbc.update("UPDATE expenses SET updated_at = '2020-01-01' WHERE id = ?", id);

        change(id, "{\"amount\":500}").andExpect(status().isOk()).andExpect(content().json("""
                {"id":%d,"name":"숙소","amount":500,"payerId":%d,"payerName":"지어낸 회원",
                 "spentOn":"2026-12-01","memo":"조식 포함"}""".formatted(id, me), JsonCompareMode.STRICT));
        assertThat(jdbc.queryForObject("SELECT updated_at > '2020-01-02' FROM expenses WHERE id = ?", Boolean.class,
                id)).isTrue();

        change(id, "{\"payerId\":null,\"spentOn\":null,\"memo\":\" \"}").andExpect(status().isOk())
                .andExpect(content().json("""
                        {"id":%d,"name":"숙소","amount":500,"payerId":null,"payerName":null,
                         "spentOn":null,"memo":null}""".formatted(id), JsonCompareMode.STRICT));
        change(id, "{\"payerId\":%d,\"spentOn\":\"2027-01-14\",\"memo\":\"새 메모\",\"name\":\"방\"}".formatted(me))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"name":"방","amount":500,"payerId":%d,"spentOn":"2027-01-14","memo":"새 메모"}"""
                        .formatted(me)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"id\":1}", "{\"name\":null}", "{\"amount\":null}", "{\"name\":\" \"}",
            "{\"amount\":1.5}", "{\"payerId\":0}", "[]", "null", "{"})
    void 잘못_고치면_그대로_남는다(String body) throws Exception {
        int id = add(full(me));
        Map<String, Object> before = row(id);

        change(id, body).andExpect(status().isBadRequest());

        assertThat(row(id)).isEqualTo(before);
    }

    @Test
    void 지우면_없어지고_다시_지우거나_고칠_수_없다() throws Exception {
        int id = add(LUNCH);

        as(owner, delete(url(id))).andExpect(status().isNoContent());

        as(owner, delete(url(id))).andExpect(status().isNotFound());
        change(id, LUNCH).andExpect(status().isNotFound());
        assertThat(count()).isZero();
    }

    @Test
    void 참여한_일행이면_남이_적은_것도_고치고_지운다() throws Exception {
        int friendMember = join(trip, friend, "MEMBER", "JOINED");
        int id = add(LUNCH);

        assertThat(body(friend)).contains("점심");
        as(friend, json(HttpMethod.PATCH, url(id), "{\"amount\":1}")).andExpect(status().isOk());
        // 고친 사람이 적은 사람이 되지는 않는다
        assertThat(row(id)).containsEntry("created_by", me);
        as(friend, delete(url(id))).andExpect(status().isNoContent());
        as(friend, json(HttpMethod.POST, url(), LUNCH)).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT created_by FROM expenses", Integer.class)).isEqualTo(friendMember);
    }

    @ParameterizedTest
    @ValueSource(strings = {"INVITED", "LEFT"})
    void 참여하지_않은_일행은_아무것도_할_수_없다(String status) throws Exception {
        int id = add(LUNCH);
        join(trip, friend, "MEMBER", status);

        blocked(friend, id, 404);
    }

    @Test
    void 일행이_아니면_친구여도_관리자여도_아무것도_할_수_없다() throws Exception {
        int id = add(LUNCH);
        jdbc.update("INSERT INTO friendships (requester_id, receiver_id, requested_at, accepted_at)"
                + " VALUES (?, ?, now(), now())", owner, friend);

        blocked(friend, id, 404);
        blocked(TestUsers.admin(jdbc), id, 404);
        blocked(TestUsers.notJoined(jdbc), id, 403);
        mvc.perform(get(url())).andExpect(status().isUnauthorized());
        mvc.perform(json(HttpMethod.POST, url(), LUNCH).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(json(HttpMethod.PATCH, url(id), LUNCH).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete(url(id)).with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void 지운_여행의_지출은_만든_사람도_볼_수_없다() throws Exception {
        int id = add(LUNCH);
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);

        blocked(owner, id, 404);
    }

    @Test
    void 다른_여행의_주소로는_고치거나_지울_수_없다() throws Exception {
        int id = add(LUNCH);
        int other = newTrip();
        join(other, owner, "OWNER", "JOINED");
        String wrong = "/api/trips/" + other + "/expenses";

        send(HttpMethod.PATCH, wrong + "/" + id, "{\"amount\":1}").andExpect(status().isNotFound());
        as(owner, delete(wrong + "/" + id)).andExpect(status().isNotFound());
        as(owner, get(wrong)).andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.items").isEmpty());
        assertThat(row(id)).containsEntry("amount", 12000);
    }

    @Test
    void CSRF_토큰이_없으면_바꿀_수_없다() throws Exception {
        int id = add(LUNCH);
        var login = TestUsers.login(owner);

        mvc.perform(json(HttpMethod.POST, url(), LUNCH).with(login)).andExpect(status().isForbidden());
        mvc.perform(json(HttpMethod.PATCH, url(id), "{\"amount\":1}").with(login)).andExpect(status().isForbidden());
        mvc.perform(delete(url(id)).with(login)).andExpect(status().isForbidden());
        assertThat(row(id)).containsEntry("amount", 12000);
        assertThat(count()).isOne();
    }

    @Test
    void 이름만_적은_사람과_나간_사람도_낸_사람이_된다() throws Exception {
        int nameOnly = nameOnly(trip);
        int left = join(trip, friend, "MEMBER", "LEFT");

        send(HttpMethod.POST, url(), paidBy(nameOnly)).andExpect(status().isCreated())
                .andExpect(content().json("{\"payerId\":%d,\"payerName\":\"지어낸 이름\"}".formatted(nameOnly)));
        send(HttpMethod.POST, url(), paidBy(left)).andExpect(status().isCreated());
        // 탈퇴하면 일행의 줄에서 사용자가 빠진다
        jdbc.update("UPDATE trip_members SET user_id = NULL, record_key = NULL WHERE id = ?", left);
        assertThat(JsonPath.<String>read(body(owner), "$.items[0].payerName")).isEqualTo("탈퇴한 일행");
    }

    @Test
    void 정산에_넣는_이_여행의_일행만_낸_사람이_된다() throws Exception {
        int invited = join(trip, friend, "MEMBER", "INVITED");
        int excluded = nameOnly(trip);
        jdbc.update("UPDATE trip_members SET in_settlement = false WHERE id = ?", excluded);
        int elsewhere = nameOnly(newTrip());
        int id = add(paidBy(me));

        for (int payer : new int[] {invited, excluded, elsewhere, 0, -1}) {
            send(HttpMethod.POST, url(), paidBy(payer)).andExpect(status().isBadRequest());
            change(id, "{\"payerId\":" + payer + "}").andExpect(status().isBadRequest());
        }
        assertThat(count()).isOne();
        assertThat(row(id)).containsEntry("payer_id", me);
    }

    @Test
    void 낸_사람이_나가도_지출은_남고_다른_값을_고칠_수_있다() throws Exception {
        int payer = join(trip, friend, "MEMBER", "JOINED");
        int id = add(paidBy(payer));
        jdbc.update("UPDATE trip_members SET status = 'LEFT' WHERE id = ?", payer);

        change(id, "{\"amount\":700}").andExpect(status().isOk())
                .andExpect(content().json("{\"amount\":700,\"payerId\":" + payer + "}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "1.0", "1e3", "\"100\"", "\"\"", "null", "true", "[1]", "{}",
            "1000000000", "2147483648", "9223372036854775808", "99999999999999999999999"})
    void 금액은_1부터_아홉_자리까지의_정수다(String amount) throws Exception {
        rejected("{\"name\":\"점심\",\"amount\":" + amount + "}");
    }

    @Test
    void 금액이나_항목을_빼면_저장되지_않는다() throws Exception {
        rejected("{\"name\":\"점심\"}");
        rejected("{\"amount\":100}");
        rejected("{}");
        add("{\"name\":\"물\",\"amount\":1}");
    }

    @Test
    void 항목은_30자_메모는_60자까지다() throws Exception {
        for (String name : List.of("null", "\"\"", "\"  \"", "\"\\u3000\"", "\"\\u200b\"", "\"가\\n나\"", "\"가\\u0000\"",
                "\"\\ud83d\"", "123", "true", "[\"점심\"]", "\"" + "가".repeat(31) + "\"")) {
            rejected("{\"name\":" + name + ",\"amount\":100}");
        }
        for (String memo : List.of("1", "\"가\\n나\"", "\"" + "가".repeat(61) + "\"")) {
            rejected("{\"name\":\"점심\",\"amount\":100,\"memo\":" + memo + "}");
        }
        add("{\"name\":\"%s\",\"amount\":100,\"memo\":\"%s\"}".formatted("가".repeat(30), "나".repeat(60)));
        add("{\"name\":\"커피 ☕ 😀\",\"amount\":100,\"memo\":\"\"}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"2027-02-29\"", "\"2027-1-4\"", "\"2027-01-14T00:00:00\"", "\"\"", "\"내일\"", "20270114",
            "\"1899-12-31\"", "\"2101-01-01\"", "\"+999999-01-01\"", "[2027,1,14]"})
    void 없는_날짜나_다른_모양은_거절한다(String date) throws Exception {
        rejected("{\"name\":\"점심\",\"amount\":100,\"spentOn\":" + date + "}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.5", "\"1000000\"", "true", "99999999999"})
    void 낸_사람은_정수인_번호만_받는다(String payer) throws Exception {
        rejected("{\"name\":\"점심\",\"amount\":100,\"payerId\":" + payer + "}");
    }

    @Test
    void 저장한_지출로_정산을_계산할_수_있다() throws Exception {
        int nameOnly = nameOnly(trip);
        add("{\"name\":\"숙소\",\"amount\":10000,\"payerId\":" + me + "}");
        List<Settlement.Expense> expenses = jdbc.query("SELECT amount, payer_id FROM expenses WHERE trip_id = ?",
                (rs, i) -> new Settlement.Expense(rs.getLong(1), rs.getObject(2, Integer.class)), trip);

        assertThat(Settlement.of(Set.of(me, nameOnly), expenses).transfers())
                .containsExactly(new Settlement.Transfer(nameOnly, me, 5000));
    }

    @Test
    void 여행을_완전히_지우면_지출도_지워진다() throws Exception {
        add(paidBy(nameOnly(trip)));

        assertThat(jdbc.update("DELETE FROM trips WHERE id = ?", trip)).isOne();

        assertThat(count()).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM trip_members", Integer.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"amount = 0", "amount = -1", "amount = 1000000000", "amount = NULL", "name = NULL", "payer_id = 1",
            "created_by = NULL", "trip_id = 1"})
    void DB도_잘못된_값을_막는다(String change) throws Exception {
        add(LUNCH);

        assertThatThrownBy(() -> jdbc.update("UPDATE expenses SET " + change))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 지출이_가리키는_일행은_지울_수_없다() throws Exception {
        int payer = nameOnly(trip);
        add(paidBy(payer));

        assertThatThrownBy(() -> jdbc.update("DELETE FROM trip_members WHERE id = ?", payer))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** 시험이 트랜잭션 하나로 묶이면 잠금이 보이지 않는다. 진짜로 저장하고 끝나면 지운다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 다른_사람이_함께_고친_값을_덮어쓰지_않는다() throws Exception {
        try {
            int id = add(full(me));

            during(transactions, jdbc, () -> jdbc.update("UPDATE expenses SET amount = 500 WHERE id = ?", id),
                    () -> change(id, "{\"memo\":\"새 메모\"}").andExpect(status().isOk()), () -> { });

            assertThat(row(id)).containsEntry("amount", 500).containsEntry("memo", "새 메모");
        } finally {
            clean();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 낸_사람을_확인한_때부터_저장할_때까지_일행의_줄을_잠근다() throws Exception {
        try {
            int payer = nameOnly(trip);
            // 적은 사람의 줄을 잡아 두면, 낸 사람을 확인한 뒤 저장하는 곳에서 멈춘다.
            // 외래 키도 낸 사람의 줄을 약하게 잠그므로, 그것만으로는 막지 못하는 잠금으로 확인한다. 정산에서 뺄 때의 UPDATE와 같다
            during(transactions, jdbc,
                    () -> jdbc.queryForList("SELECT id FROM trip_members WHERE id = ? FOR UPDATE", me),
                    () -> add(paidBy(payer)),
                    () -> assertThatThrownBy(() -> jdbc.queryForList(
                            "SELECT id FROM trip_members WHERE id = ? FOR NO KEY UPDATE NOWAIT", payer))
                            .hasMessageContaining("could not obtain lock"));

            assertThat(count()).isOne();
        } finally {
            clean();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PATCH", "DELETE"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 여행의_줄을_지출과_일행보다_먼저_잠근다(String method) throws Exception {
        try {
            int id = add(paidBy(me));

            // 여행에서 기다리는 동안 지출과 일행을 잠글 수 있어야, 일행을 이을 때 서로 기다리다 멈추지 않는다
            during(transactions, jdbc, this::holdTrip, () -> write(method, owner, id).andExpect(status().is2xxSuccessful()),
                    () -> {
                        jdbc.queryForList("SELECT id FROM trip_members WHERE id = ? FOR UPDATE NOWAIT", me);
                        jdbc.queryForList("SELECT id FROM expenses WHERE id = ? FOR UPDATE NOWAIT", id);
                    });

            assertThat(count()).isEqualTo(switch (method) {
                case "POST" -> 2;
                case "PATCH" -> 1;
                default -> 0;
            });
        } finally {
            clean();
        }
    }

    @ParameterizedTest
    @CsvSource({"POST, 나감", "PATCH, 나감", "DELETE, 나감", "POST, 지움", "PATCH, 지움", "DELETE, 지움",
            "POST, 완전히 지움", "PATCH, 완전히 지움", "DELETE, 완전히 지움"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 기다리는_사이에_권한이_없어지면_저장하지_않는다(String method, String change) throws Exception {
        try {
            int member = join(trip, friend, "MEMBER", "JOINED");
            int id = add(LUNCH);
            Map<String, Object> before = row(id);

            during(transactions, jdbc, () -> {
                holdTrip();
                switch (change) {
                    case "나감" -> jdbc.update("UPDATE trip_members SET status = 'LEFT' WHERE id = ?", member);
                    case "지움" -> jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
                    default -> jdbc.update("DELETE FROM trips WHERE id = ?", trip);
                }
            }, () -> write(method, friend, id).andExpect(status().isNotFound()), () -> { });

            if (change.equals("완전히 지움")) {
                assertThat(count()).isZero();
            } else {
                assertThat(count()).isOne();
                assertThat(row(id)).isEqualTo(before);
            }
        } finally {
            clean();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 적은_사람은_잠근_뒤에_다시_확인한_일행이다() throws Exception {
        try {
            int old = join(trip, friend, "MEMBER", "JOINED");
            var changed = new AtomicInteger();

            during(transactions, jdbc, () -> {
                holdTrip();
                jdbc.update("DELETE FROM trip_members WHERE id = ?", old);
                changed.set(join(trip, friend, "MEMBER", "JOINED"));
            }, () -> write("POST", friend, 0).andExpect(status().isCreated()), () -> { });

            assertThat(jdbc.queryForObject("SELECT created_by FROM expenses", Integer.class)).isEqualTo(changed.get());
        } finally {
            clean();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 다른_여행의_지출은_기다리지_않는다() throws Exception {
        int other = newTrip();
        try {
            int id = add(LUNCH);

            new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                jdbc.queryForList("SELECT id FROM trips WHERE id = ? FOR UPDATE", other);
                var sent = new CompletableFuture<Void>();
                Thread.startVirtualThread(() -> {
                    try {
                        for (String method : List.of("POST", "PATCH", "DELETE")) {
                            write(method, owner, id).andExpect(status().is2xxSuccessful());
                        }
                        sent.complete(null);
                    } catch (Throwable e) {
                        sent.completeExceptionally(e);
                    }
                });
                assertThat(sent).succeedsWithin(10, TimeUnit.SECONDS);
            });
        } finally {
            jdbc.update("DELETE FROM trips WHERE id = ?", other);
            clean();
        }
    }

    /** 지출 API가 여행을 잠그는 것과 같은 세기다. 더 약하게 잠그면 기다리지 않는다. */
    private void holdTrip() {
        jdbc.queryForList("SELECT id FROM trips WHERE id = ? FOR NO KEY UPDATE", trip);
    }

    /** id는 POST에서 쓰지 않는다. */
    private ResultActions write(String method, int user, int id) throws Exception {
        return as(user, json(HttpMethod.valueOf(method), method.equals("POST") ? url() : url(id), LUNCH));
    }

    interface Step {
        void run() throws Exception;
    }

    /** first를 저장하기 전에 request를 보내고, request가 잠금을 기다릴 때 check를 한 다음 first를 저장한다. */
    static void during(PlatformTransactionManager transactions, JdbcTemplate jdbc, Runnable first, Step request,
            Step check) throws Exception {
        var sent = new CompletableFuture<Void>();
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            first.run();
            Thread.startVirtualThread(() -> {
                try {
                    request.run();
                    sent.complete(null);
                } catch (Throwable e) {
                    sent.completeExceptionally(e);
                }
            });
            try {
                long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) == 0) {
                    assertThat(sent).as("기다리지 않고 끝났다").isNotDone();
                    assertThat(System.nanoTime()).as("10초 동안 잠금을 기다리지 않았다").isLessThan(end);
                    Thread.sleep(20);
                }
                check.run();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        sent.get(10, TimeUnit.SECONDS);
    }

    private void clean() {
        jdbc.update("DELETE FROM trips WHERE id = ?", trip);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", owner, friend);
    }

    private void blocked(int user, int id, int status) throws Exception {
        Map<String, Object> before = row(id);
        as(user, get(url())).andExpect(status().is(status));
        as(user, json(HttpMethod.POST, url(), LUNCH)).andExpect(status().is(status));
        as(user, json(HttpMethod.PATCH, url(id), "{\"amount\":1}")).andExpect(status().is(status));
        as(user, delete(url(id))).andExpect(status().is(status));
        assertThat(row(id)).isEqualTo(before);
        assertThat(count()).isOne();
    }

    private void rejected(String body) throws Exception {
        int before = count();
        send(HttpMethod.POST, url(), body).andExpect(status().isBadRequest());
        assertThat(count()).isEqualTo(before);
    }

    private int add(String body) throws Exception {
        return JsonPath.read(send(HttpMethod.POST, url(), body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions change(int id, String body) throws Exception {
        return send(HttpMethod.PATCH, url(id), body);
    }

    private ResultActions send(HttpMethod method, String url, String body) throws Exception {
        return as(owner, json(method, url, body));
    }

    private static MockHttpServletRequestBuilder json(HttpMethod method, String url, String body) {
        return MockMvcRequestBuilders.request(method, url).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private ResultActions as(int user, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()));
    }

    private long revision() {
        return jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Long.class, trip);
    }

    private String body(int user) throws Exception {
        return as(user, get(url())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static String full(int payer) {
        return ("{\"name\":\"숙소\",\"amount\":999999999,\"payerId\":%d,\"spentOn\":\"2026-12-01\","
                + "\"memo\":\"조식 포함\"}").formatted(payer);
    }

    private static String paidBy(int payer) {
        return "{\"name\":\"숙소\",\"amount\":100,\"payerId\":%d}".formatted(payer);
    }

    private String url() {
        return "/api/trips/" + trip + "/expenses";
    }

    private String url(int id) {
        return url() + "/" + id;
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

    private int nameOnly(int trip) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, name, status) VALUES (?, '지어낸 이름', 'NAME_ONLY')"
                + " RETURNING id", Integer.class, trip);
    }

    private Map<String, Object> row(int id) {
        return jdbc.queryForMap("SELECT * FROM expenses WHERE id = ?", id);
    }

    private int count() {
        return jdbc.queryForObject("SELECT count(*) FROM expenses", Integer.class);
    }
}
