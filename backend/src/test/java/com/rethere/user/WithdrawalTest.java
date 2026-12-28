package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 탈퇴. 잠금과 외래 키를 진짜로 보려고 시험마다 되돌리지 않고, 사람과 여행을 새로 만든다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class WithdrawalTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    int me;
    int friend;

    @BeforeEach
    void 두_사람() {
        me = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
    }

    @Test
    void 사용자와_로그인_수단_동의_친구_알림이_지워진다() throws Exception {
        jdbc.update("INSERT INTO user_logins VALUES ('KAKAO', ?, ?), ('NAVER', ?, ?)", "k" + me, me, "n" + me, me);
        jdbc.update("INSERT INTO user_consents VALUES (?, 'TERMS', now()), (?, 'NAVER_MAP', now())", me, me);
        jdbc.update("INSERT INTO friendships (requester_id, receiver_id, requested_at) VALUES (?, ?, now())", me, friend);
        jdbc.update("INSERT INTO notifications (user_id, type, target_id, actor_id, send_at)"
                + " VALUES (?, 'FRIEND_REQUEST', ?, ?, now())", friend, me, me);

        withdraw(204);

        assertThat(count("users WHERE id = ?", me)).isZero();
        assertThat(count("user_logins WHERE user_id = ?", me)).isZero();
        assertThat(count("user_consents WHERE user_id = ?", me)).isZero();
        assertThat(count("friendships WHERE requester_id = ?", me)).isZero();
        assertThat(count("notifications WHERE actor_id = ?", me)).isZero();
        assertThat(count("users WHERE id = ?", friend)).isOne();
        mvc.perform(get("/api/me").with(TestUsers.login(me))).andExpect(status().isUnauthorized());
    }

    @Test
    void 가장_먼저_들어온_일행이_만든_사람이_되고_지출과_메모는_남는다() throws Exception {
        int trip = trip();
        int mine = join(trip, me, "OWNER", "JOINED", 0);
        int late = join(trip, TestUsers.member(jdbc), "MEMBER", "JOINED", 3);
        int first = join(trip, friend, "MEMBER", "JOINED", 2);
        // 더 먼저 들어왔어도 나간 사람은 만든 사람이 되지 않는다
        join(trip, TestUsers.member(jdbc), "MEMBER", "LEFT", 1);
        fill(trip, mine, first);
        long revision = revision(trip);

        withdraw(204);

        assertThat(jdbc.queryForObject("SELECT id FROM trip_members WHERE trip_id = ? AND role = 'OWNER'",
                Integer.class, trip)).isEqualTo(first).isNotEqualTo(late);
        assertThat(jdbc.queryForMap("SELECT * FROM trip_members WHERE id = ?", mine))
                .containsEntry("user_id", null).containsEntry("name", null).containsEntry("record_key", null)
                .containsEntry("status", "LEFT").containsEntry("in_settlement", true);
        // 금액이 바뀌지 않으므로 이미 누른 송금 확인도 그대로다
        assertThat(revision(trip)).isEqualTo(revision);
        assertThat(count("settlement_checks WHERE trip_id = ?", trip)).isOne();
        // 이어받은 사람에게만 알린다
        assertThat(jdbc.queryForList("SELECT user_id FROM notifications WHERE type = 'TRIP_HANDED_OVER' AND target_id = ?",
                Integer.class, trip)).containsExactly(friend);
        mvc.perform(get("/api/notifications").with(TestUsers.login(friend)))
                .andExpect(jsonPath("$[0].type").value("TRIP_HANDED_OVER")).andExpect(jsonPath("$[0].title").value("지어낸 여행"));
        mvc.perform(get("/api/trips/" + trip + "/expenses").with(TestUsers.login(friend))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].payerName").value("탈퇴한 일행"));
        mvc.perform(get("/api/trips/" + trip + "/memos").with(TestUsers.login(friend))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].authorName").value("탈퇴한 일행"));
    }

    @Test
    void 지출이_하나도_없으면_정산에서도_빠진다() throws Exception {
        int trip = trip();
        join(trip, friend, "OWNER", "JOINED", 0);
        int mine = join(trip, me, "MEMBER", "JOINED", 1);
        long revision = revision(trip);

        withdraw(204);

        assertThat(jdbc.queryForMap("SELECT * FROM trip_members WHERE id = ?", mine))
                .containsEntry("status", "LEFT").containsEntry("in_settlement", false);
        assertThat(revision(trip)).isGreaterThan(revision);
        assertThat(count("notifications WHERE type = 'TRIP_HANDED_OVER' AND target_id = ?", trip)).isZero();
    }

    @Test
    void 참여한_일행이_없는_여행은_지출과_메모까지_지운다() throws Exception {
        int trip = trip();
        int mine = join(trip, me, "OWNER", "JOINED", 0);
        int left = join(trip, friend, "MEMBER", "LEFT", 1);
        jdbc.update("INSERT INTO trip_members (trip_id, name, status) VALUES (?, '지어낸 이름', 'NAME_ONLY')", trip);
        fill(trip, mine, left);

        withdraw(204);

        assertThat(count("trips WHERE id = ?", trip)).isZero();
        assertThat(count("trip_members WHERE trip_id = ?", trip)).isZero();
        assertThat(count("expenses WHERE trip_id = ?", trip)).isZero();
        assertThat(count("trip_memos WHERE trip_id = ?", trip)).isZero();
    }

    @Test
    void 남의_여행은_만든_사람이_그대로이고_초대만_받았으면_정산에_넣지_않는다() throws Exception {
        int joined = trip();
        int owner = join(joined, friend, "OWNER", "JOINED", 0);
        join(joined, me, "MEMBER", "JOINED", 1);
        int invited = trip();
        join(invited, friend, "OWNER", "JOINED", 0);
        int invite = join(invited, me, "MEMBER", "INVITED", 1);
        long revision = revision(invited);

        withdraw(204);

        assertThat(count("trip_members WHERE role = 'OWNER' AND id = ?", owner)).isOne();
        assertThat(jdbc.queryForMap("SELECT * FROM trip_members WHERE id = ?", invite))
                .containsEntry("user_id", null).containsEntry("in_settlement", false);
        assertThat(revision(invited)).isEqualTo(revision);
    }

    @Test
    void 탈퇴하는_사이에_새_여행에_들어가면_409이고_아무것도_바뀌지_않는다() throws Exception {
        int trip = trip();
        join(trip, me, "OWNER", "JOINED", 0);
        var response = new CompletableFuture<Integer>();

        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            // 아직 저장이 끝나지 않아 탈퇴에는 보이지 않는다. 외래 키가 사용자의 줄을 잡고 있어서 탈퇴가 기다린다
            join(trip(), me, "OWNER", "JOINED", 0);
            Thread.startVirtualThread(() -> {
                try {
                    response.complete(mvc.perform(delete("/api/me").with(TestUsers.login(me)).with(csrf()))
                            .andReturn().getResponse().getStatus());
                } catch (Throwable e) {
                    response.completeExceptionally(e);
                }
            });
            waitForLock();
        });

        assertThat(response.get(10, TimeUnit.SECONDS)).isEqualTo(409);
        assertThat(count("trip_members WHERE role = 'OWNER' AND user_id = ?", me)).isEqualTo(2);
        withdraw(204);
    }

    @Test
    void 로그인하지_않았거나_토큰이_없으면_탈퇴할_수_없다() throws Exception {
        mvc.perform(delete("/api/me").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/me").with(TestUsers.login(me))).andExpect(status().isForbidden());
        assertThat(count("users WHERE id = ?", me)).isOne();
    }

    private void withdraw(int expected) throws Exception {
        mvc.perform(delete("/api/me").with(TestUsers.login(me)).with(csrf())).andExpect(status().is(expected));
    }

    private int trip() {
        return jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-14', 1)"
                + " RETURNING id", Integer.class);
    }

    /** @return 일행 번호. minutes가 작을수록 먼저 들어왔다 */
    private int join(int trip, int user, String role, String status, int minutes) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, now() + ? * interval '1 minute', gen_random_uuid()) RETURNING id",
                Integer.class, trip, user, role, status, minutes);
    }

    /** 내가 낸 지출, 내가 적은 메모, 나에게 보낸 송금 확인. 모두 나의 일행 줄을 가리킨다. */
    private void fill(int trip, int mine, int other) {
        jdbc.update("INSERT INTO expenses (trip_id, name, amount, payer_id, created_by) VALUES (?, '점심', 300, ?, ?)",
                trip, mine, mine);
        jdbc.update("INSERT INTO trip_memos (trip_id, content, created_by, updated_by) VALUES (?, '우산', ?, ?)",
                trip, mine, mine);
        jdbc.update("INSERT INTO settlement_checks (trip_id, from_id, to_id, type, amount, revision)"
                + " VALUES (?, ?, ?, 'SENT', 100, 0)", trip, other, mine);
    }

    private long revision(int trip) {
        return jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Long.class, trip);
    }

    private int count(String fromWhere, int id) {
        return jdbc.queryForObject("SELECT count(*) FROM " + fromWhere, Integer.class, id);
    }

    private void waitForLock() {
        Instant giveUp = Instant.now().plus(Duration.ofSeconds(10));
        while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) == 0) {
            assertThat(Instant.now()).as("탈퇴가 기다리지 않는다").isBefore(giveUp);
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
