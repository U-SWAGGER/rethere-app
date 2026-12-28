package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.user.TestUsers;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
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
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 이름만 적은 사람과 가입한 일행 잇기. 이름은 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class MemberLinkTest {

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
    /** 일행 번호다. */
    int ownerRow;
    int friendRow;
    int nameOnly;

    @BeforeEach
    void 이름만_적은_사람이_가입해서_들어온_여행() {
        owner = user("주희");
        friend = user("현우");
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-30', 2)"
                + " RETURNING id", Integer.class);
        ownerRow = join(owner, "OWNER", "JOINED");
        friendRow = join(friend, "MEMBER", "JOINED");
        nameOnly = nameOnly("우");
    }

    @Test
    void 지출이_옮겨_가고_총액은_그대로이며_한_사람으로_센다() throws Exception {
        spend(9000, nameOnly);
        spend(3000, ownerRow);
        spend(1000, null);
        settlement("{\"total\":13000,\"memberCount\":3}");
        link(owner, nameOnly, friendRow).andExpect(status().isNoContent());

        settlement("{\"total\":13000,\"memberCount\":2,\"missingPayers\":1}");
        assertThat(jdbc.queryForList("SELECT payer_id FROM expenses WHERE trip_id = ? ORDER BY id", Integer.class, trip))
                .containsExactly(friendRow, ownerRow, null);
        mvc.perform(get(url("")).with(TestUsers.login(friend))).andExpect(content().json("""
                [{"id":%d,"name":"주희"},{"id":%d,"name":"현우","status":"JOINED","inSettlement":true,"me":true}]
                """.formatted(ownerRow, friendRow), JsonCompareMode.LENIENT));
    }

    @Test
    void 만든_사람이_아니면_남을_잇지_못한다() throws Exception {
        int other = join(user("민지"), "MEMBER", "JOINED");
        link(friend, nameOnly, other).andExpect(status().isForbidden());
        link(friend, nameOnly, ownerRow).andExpect(status().isForbidden());
        link(TestUsers.member(jdbc), nameOnly, friendRow).andExpect(status().isNotFound());
        mvc.perform(post(url("/" + nameOnly + "/link")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"memberId\":" + friendRow + "}")).andExpect(status().isUnauthorized());
        assertThat(rows()).contains(nameOnly);
    }

    @Test
    void 낸_지출이_없으면_본인이_바로_잇는다() throws Exception {
        spend(3000, ownerRow);
        link(friend, nameOnly, friendRow).andExpect(status().isNoContent());
        assertThat(rows()).containsExactly(ownerRow, friendRow);
        settlement("{\"total\":3000,\"memberCount\":2}");
    }

    @Test
    void 낸_지출이_있으면_만든_사람이_확인해야_이어진다() throws Exception {
        spend(9000, nameOnly);
        long revision = revision();
        link(friend, nameOnly, friendRow).andExpect(status().isAccepted()).andExpect(content().json("{\"asked\":true}"));

        // 확인하기 전에는 정산이 그대로다
        assertThat(rows()).containsExactly(ownerRow, friendRow, nameOnly);
        assertThat(payer()).isEqualTo(nameOnly);
        assertThat(revision()).isEqualTo(revision);
        mvc.perform(get(url("")).with(TestUsers.login(owner))).andExpect(content().json("""
                [{"id":%d},{"id":%d,"linkToId":%d},{"id":%d}]
                """.formatted(ownerRow, friendRow, nameOnly, nameOnly), JsonCompareMode.LENIENT));
        // 본인이 여러 번 눌러도 이어지지 않는다
        link(friend, nameOnly, friendRow).andExpect(status().isAccepted());

        link(owner, nameOnly, friendRow).andExpect(status().isNoContent());
        assertThat(rows()).containsExactly(ownerRow, friendRow);
        assertThat(payer()).isEqualTo(friendRow);
        assertThat(asked(friendRow)).isNull();
    }

    @Test
    void 한_이름을_둘이_부탁하면_확인한_사람만_이어지고_나머지는_없어진다() throws Exception {
        int another = user("민지");
        int other = join(another, "MEMBER", "JOINED");
        spend(9000, nameOnly);
        link(friend, nameOnly, friendRow).andExpect(status().isAccepted());
        link(another, nameOnly, other).andExpect(status().isAccepted());
        link(owner, nameOnly, other).andExpect(status().isNoContent());
        assertThat(rows()).containsExactly(ownerRow, friendRow, other);
        assertThat(payer()).isEqualTo(other);
        assertThat(asked(friendRow)).isNull();
    }

    @Test
    void 부탁은_본인과_만든_사람만_없앤다() throws Exception {
        int another = user("민지");
        join(another, "MEMBER", "JOINED");
        spend(9000, nameOnly);
        for (int user : List.of(friend, owner)) {
            link(friend, nameOnly, friendRow).andExpect(status().isAccepted());
            unask(another, friendRow).andExpect(status().isForbidden());
            unask(TestUsers.member(jdbc), friendRow).andExpect(status().isNotFound());
            assertThat(asked(friendRow)).isEqualTo(nameOnly);
            unask(user, friendRow).andExpect(status().isNoContent());
            assertThat(asked(friendRow)).isNull();
        }
        assertThat(payer()).isEqualTo(nameOnly);
    }

    @Test
    void 나가면_부탁도_없어진다() throws Exception {
        spend(9000, nameOnly);
        link(friend, nameOnly, friendRow).andExpect(status().isAccepted());
        mvc.perform(delete(url("/" + friendRow)).with(TestUsers.login(friend)).with(csrf())).andExpect(status().isNoContent());
        assertThat(asked(friendRow)).isNull();
        link(friend, nameOnly, friendRow).andExpect(status().isNotFound());
    }

    /** 본인이 잇는 동안 그 이름으로 지출이 저장되면, 확인 없이 옮겨지지 않아야 한다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 저장되는_중인_지출이_있으면_본인은_바로_잇지_못한다() throws Exception {
        try {
            during(() -> spendByApi(nameOnly).andExpect(status().isCreated()),
                    () -> link(friend, nameOnly, friendRow).andExpect(status().isAccepted()));
            assertThat(payer()).isEqualTo(nameOnly);
        } finally {
            clean();
        }
    }

    @Test
    void 이미_이은_이름은_다시_잇지_못한다() throws Exception {
        int other = join(user("민지"), "MEMBER", "JOINED");
        link(owner, nameOnly, friendRow).andExpect(status().isNoContent());
        link(owner, nameOnly, other).andExpect(status().isNotFound());
        link(owner, nameOnly, friendRow).andExpect(status().isNotFound());
        assertThat(rows()).containsExactly(ownerRow, friendRow, other);
    }

    @Test
    void 참여한_일행하고만_잇는다() throws Exception {
        int invited = join(user("민지"), "MEMBER", "INVITED");
        int left = join(user("서연"), "MEMBER", "LEFT");
        for (int row : List.of(invited, left, ownerRow, nameOnly, nameOnly("지호"))) {
            link(owner, nameOnly, row).andExpect(status().isBadRequest());
        }
        // 가입한 사람의 줄은 없애지 않는다
        link(owner, friendRow, friendRow).andExpect(status().isBadRequest());
        link(owner, left, friendRow).andExpect(status().isBadRequest());
        assertThat(rows()).hasSize(6);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"memberId\":null}", "{\"memberId\":\"1\"}", "{\"memberId\":1.5}"})
    void 잘못된_번호는_받지_않는다(String body) throws Exception {
        mvc.perform(post(url("/" + nameOnly + "/link")).with(TestUsers.login(owner)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
    }

    @Test
    void 다른_여행의_일행과_지운_여행은_404다() throws Exception {
        int other = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('다른 여행', '2027-01-30', 1)"
                + " RETURNING id", Integer.class);
        int stranger = jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, status, joined_at, record_key)"
                + " VALUES (?, ?, 'JOINED', now(), gen_random_uuid()) RETURNING id", Integer.class, other, friend);
        int name = jdbc.queryForObject("INSERT INTO trip_members (trip_id, name, status) VALUES (?, '남', 'NAME_ONLY')"
                + " RETURNING id", Integer.class, other);
        link(owner, nameOnly, stranger).andExpect(status().isNotFound());
        link(owner, name, friendRow).andExpect(status().isNotFound());
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        link(owner, nameOnly, friendRow).andExpect(status().isNotFound());
    }

    @Test
    void 송금_확인은_옮겨지지만_다시_확인받는다() throws Exception {
        int other = join(user("민지"), "MEMBER", "JOINED");
        check(ownerRow, nameOnly, "SENT", 3000, "2027-01-01");
        check(nameOnly, other, "RECEIVED", 2000, "2027-01-02");
        check(ownerRow, other, "SENT", 1000, "2027-01-03");
        link(owner, nameOnly, friendRow).andExpect(status().isNoContent());

        assertThat(checks()).containsExactly(ownerRow + " " + friendRow + " SENT 3000",
                friendRow + " " + other + " RECEIVED 2000", ownerRow + " " + other + " SENT 1000");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM settlement_checks c JOIN trips t ON t.id = c.trip_id"
                + " WHERE t.id = ? AND c.revision = t.settlement_revision", Integer.class, trip)).isZero();
        settlement("""
                {"previousChecks":[{"toId":%d,"toName":"현우","amount":3000},{"fromName":"현우","amount":2000},{"amount":1000}]}
                """.formatted(friendRow));
    }

    @Test
    void 두_사람끼리의_확인은_지우고_겹치면_나중에_누른_것을_남긴다() throws Exception {
        int other = join(user("민지"), "MEMBER", "JOINED");
        check(friendRow, nameOnly, "SENT", 100, "2027-01-01");
        check(nameOnly, friendRow, "RECEIVED", 200, "2027-01-01");
        // 이름만 적은 쪽이 나중
        check(ownerRow, friendRow, "SENT", 300, "2027-01-01");
        check(ownerRow, nameOnly, "SENT", 400, "2027-01-02");
        // 가입한 쪽이 나중
        check(nameOnly, other, "RECEIVED", 500, "2027-01-03");
        check(friendRow, other, "RECEIVED", 600, "2027-01-04");
        // 종류가 다르면 겹치지 않는다
        check(friendRow, other, "SENT", 700, "2027-01-05");
        link(owner, nameOnly, friendRow).andExpect(status().isNoContent());

        assertThat(checks()).containsExactly(ownerRow + " " + friendRow + " SENT 400",
                friendRow + " " + other + " RECEIVED 600", friendRow + " " + other + " SENT 700");
    }

    /** 이름만 적은 줄을 가리키는 메모를 억지로 넣어 마지막 단계가 실패하게 한다. API로는 생기지 않는다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 옮기다_실패하면_모두_되돌아간다() {
        try {
            spend(9000, nameOnly);
            check(ownerRow, nameOnly, "SENT", 3000, "2027-01-01");
            jdbc.update("INSERT INTO trip_memos (trip_id, content, created_by, updated_by) VALUES (?, '지어낸 메모', ?, ?)",
                    trip, nameOnly, nameOnly);
            long revision = revision();
            assertThat(catchThrowable(() -> link(owner, nameOnly, friendRow))).isNotNull();

            assertThat(rows()).containsExactly(ownerRow, friendRow, nameOnly);
            assertThat(jdbc.queryForObject("SELECT payer_id FROM expenses WHERE trip_id = ?", Integer.class, trip))
                    .isEqualTo(nameOnly);
            assertThat(checks()).containsExactly(ownerRow + " " + nameOnly + " SENT 3000");
            assertThat(revision()).isEqualTo(revision);
        } finally {
            clean();
        }
    }

    /** 지출 API로 진짜 저장하는 동안 잇는다. 방금 저장된 지출도 옮겨야 한다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 저장되는_중인_지출도_옮긴다() throws Exception {
        try {
            during(() -> spendByApi(nameOnly).andExpect(status().isCreated()),
                    () -> link(owner, nameOnly, friendRow).andExpect(status().isNoContent()));
            assertThat(jdbc.queryForObject("SELECT payer_id FROM expenses WHERE trip_id = ?", Integer.class, trip))
                    .isEqualTo(friendRow);
        } finally {
            clean();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 잇는_동안_그_이름으로_적은_지출은_저장되지_않는다() throws Exception {
        try {
            during(() -> link(owner, nameOnly, friendRow).andExpect(status().isNoContent()),
                    () -> spendByApi(nameOnly).andExpect(status().isBadRequest()));
        } finally {
            clean();
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    /** first를 저장하기 전에 request를 보내고, request가 잠금을 기다리는 것을 본 다음 first를 저장한다. */
    private void during(Step first, Step request) throws Exception {
        var sent = new CompletableFuture<Void>();
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            try {
                first.run();
                Thread.startVirtualThread(() -> {
                    try {
                        request.run();
                        sent.complete(null);
                    } catch (Throwable e) {
                        sent.completeExceptionally(e);
                    }
                });
                long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) == 0) {
                    assertThat(sent).as("기다리지 않고 끝났다").isNotDone();
                    assertThat(System.nanoTime()).as("10초 동안 잠금을 기다리지 않았다").isLessThan(end);
                    Thread.sleep(20);
                }
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        sent.get(10, TimeUnit.SECONDS);
    }

    private String url(String path) {
        return "/api/trips/" + trip + "/members" + path;
    }

    private ResultActions link(int user, int row, int member) throws Exception {
        return mvc.perform(post(url("/" + row + "/link")).with(TestUsers.login(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"memberId\":" + member + "}"));
    }

    private ResultActions unask(int user, int row) throws Exception {
        return mvc.perform(delete(url("/" + row + "/link-request")).with(TestUsers.login(user)).with(csrf()));
    }

    private Integer asked(int row) {
        return jdbc.queryForObject("SELECT link_to_id FROM trip_members WHERE id = ?", Integer.class, row);
    }

    private Integer payer() {
        return jdbc.queryForObject("SELECT payer_id FROM expenses WHERE trip_id = ?", Integer.class, trip);
    }

    private void settlement(String json) throws Exception {
        mvc.perform(get("/api/trips/" + trip + "/settlement").with(TestUsers.login(owner))).andExpect(status().isOk())
                .andExpect(content().json(json, JsonCompareMode.LENIENT));
    }

    private ResultActions spendByApi(int payer) throws Exception {
        return mvc.perform(post("/api/trips/" + trip + "/expenses").with(TestUsers.login(owner)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"점심\",\"amount\":9000,\"payerId\":" + payer + "}"));
    }

    private void spend(int amount, Integer payer) {
        jdbc.update("INSERT INTO expenses (trip_id, name, amount, payer_id, created_by) VALUES (?, '점심', ?, ?, ?)",
                trip, amount, payer, ownerRow);
    }

    /** 지금 정산 버전에서 누른 확인. */
    private void check(int from, int to, String type, int amount, String at) {
        jdbc.update("INSERT INTO settlement_checks (trip_id, from_id, to_id, type, amount, revision, checked_at)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?::timestamptz)", trip, from, to, type, amount, revision(), at);
    }

    private List<String> checks() {
        return jdbc.queryForList("SELECT concat_ws(' ', from_id, to_id, type, amount) FROM settlement_checks"
                + " WHERE trip_id = ? ORDER BY checked_at", String.class, trip);
    }

    private List<Integer> rows() {
        return jdbc.queryForList("SELECT id FROM trip_members WHERE trip_id = ? ORDER BY id", Integer.class, trip);
    }

    private long revision() {
        return jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Long.class, trip);
    }

    private int user(String nickname) {
        int id = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = ? WHERE id = ?", nickname, id);
        return id;
    }

    private int nameOnly(String name) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, name, status) VALUES (?, ?, 'NAME_ONLY') RETURNING id",
                Integer.class, trip, name);
    }

    private int join(int user, String role, String status) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, CASE WHEN ? = 'JOINED' THEN now() END, gen_random_uuid()) RETURNING id",
                Integer.class, trip, user, role, status, status);
    }

    private void clean() {
        jdbc.update("DELETE FROM trips WHERE id = ?", trip);
        jdbc.update("DELETE FROM notifications WHERE user_id IN (?, ?)", owner, friend);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", owner, friend);
    }
}
