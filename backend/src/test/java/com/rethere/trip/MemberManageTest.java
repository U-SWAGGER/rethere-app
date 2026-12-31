package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.CopiedDb;
import com.rethere.user.TestUsers;
import java.util.List;
import java.util.Map;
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

/** 이름만 적기, 나가기, 내보내기, 정산에서 빼기. 이름은 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class MemberManageTest {

    @Container
    @ServiceConnection
    static final CopiedDb DB = new CopiedDb();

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

    @BeforeEach
    void 두_사람의_여행() {
        owner = user("주희");
        friend = user("현우");
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-30', 2)"
                + " RETURNING id", Integer.class);
        ownerRow = join(owner, "OWNER", "JOINED");
        friendRow = join(friend, "MEMBER", "JOINED");
    }

    @Test
    void 일행이면_누구나_이름만_적고_정산_인원이_늘어난다() throws Exception {
        long revision = revision();
        String body = add(friend, "\"  민지 \"").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(body, "$.id");

        // 더한 뒤의 답과 목록의 줄이 같다
        String list = mvc.perform(get(url("")).with(TestUsers.login(friend))).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Map<String, Object>>read(list, "$[2]")).isEqualTo(JsonPath.read(body, "$"))
                .isEqualTo(Map.of("id", id, "name", "민지", "status", "NAME_ONLY", "inSettlement", true, "owner", false, "me", false));
        assertThat(revision()).isEqualTo(revision + 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\"", "\"  \"", "3", "\"열세글자가넘는이름은안된다\"", "\"두\\n줄\"", "\"\\u200b\""})
    void 잘못된_이름은_받지_않는다(String name) throws Exception {
        add(owner, name).andExpect(status().isBadRequest());
        assertThat(count()).isEqualTo(2);
    }

    @Test
    void 같은_이름은_받지_않지만_뺀_사람의_이름은_다시_쓴다() throws Exception {
        add(owner, "\"현우\"").andExpect(status().isConflict());
        int id = nameOnly("민지");
        add(owner, "\"민지\"").andExpect(status().isConflict());
        exclude(owner, id).andExpect(status().isNoContent());
        add(owner, "\"민지\"").andExpect(status().isCreated());
    }

    @Test
    void 나가면_바로_볼_수_없고_줄은_남는다() throws Exception {
        spend(ownerRow);
        long revision = revision();
        remove(friend, friendRow).andExpect(status().isNoContent());

        assertRow(friendRow, "LEFT", true);
        // 지출이 있으면 계속 나누므로 정산은 그대로다
        assertThat(revision()).isEqualTo(revision);
        for (String path : List.of("", "/members", "/memos", "/expenses", "/settlement")) {
            mvc.perform(get("/api/trips/" + trip + path).with(TestUsers.login(friend))).andExpect(status().isNotFound());
        }
        add(friend, "\"민지\"").andExpect(status().isNotFound());
        remove(friend, friendRow).andExpect(status().isNotFound());
    }

    @Test
    void 나간_때를_적고_초대만_받은_사람은_적지_않는다() throws Exception {
        int invited = join(user("지어낸 손님"), "MEMBER", "INVITED");
        mvc.perform(delete("/api/trips/" + trip + "/members/" + friendRow).with(TestUsers.login(friend)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/trips/" + trip + "/members/" + invited).with(TestUsers.login(owner)).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT left_at IS NOT NULL FROM trip_members WHERE id = ?", Boolean.class, friendRow))
                .isTrue();
        assertThat(jdbc.queryForObject("SELECT left_at IS NULL FROM trip_members WHERE id = ?", Boolean.class, invited)).isTrue();
    }

    @Test
    void 지출이_없을_때_나가면_정산에서도_빠진다() throws Exception {
        remove(friend, friendRow).andExpect(status().isNoContent());
        assertRow(friendRow, "LEFT", false);
    }

    @Test
    void 만든_사람만_내보내고_두_번_눌러도_정산에서_빠지지_않는다() throws Exception {
        int other = user("민지");
        int otherRow = join(other, "MEMBER", "JOINED");
        spend(ownerRow);
        remove(friend, otherRow).andExpect(status().isForbidden());
        remove(TestUsers.member(jdbc), otherRow).andExpect(status().isNotFound());
        mvc.perform(delete(url("/" + otherRow)).with(csrf())).andExpect(status().isUnauthorized());
        assertRow(otherRow, "JOINED", true);

        remove(owner, otherRow).andExpect(status().isNoContent());
        remove(owner, otherRow).andExpect(status().isNoContent());
        assertRow(otherRow, "LEFT", true);
        mvc.perform(get("/api/trips/" + trip).with(TestUsers.login(other))).andExpect(status().isNotFound());
    }

    @Test
    void 초대만_받은_사람을_내보내면_정산에_들어가지_않는다() throws Exception {
        int invited = join(user("민지"), "MEMBER", "INVITED");
        spend(ownerRow);
        remove(owner, invited).andExpect(status().isNoContent());
        assertRow(invited, "LEFT", false);
    }

    @Test
    void 만든_사람은_나갈_수_없고_이름만_적은_사람은_내보내지_않는다() throws Exception {
        remove(owner, ownerRow).andExpect(status().isBadRequest());
        remove(friend, ownerRow).andExpect(status().isForbidden());
        remove(owner, nameOnly("민지")).andExpect(status().isBadRequest());
        assertRow(ownerRow, "JOINED", true);
    }

    @Test
    void 내보낸_사람은_전에_받은_초대로_들어오지_못하고_다시_불러야_한다() throws Exception {
        jdbc.update("UPDATE trip_members SET invited_until = now() + interval '7 days' WHERE id = ?", friendRow);
        remove(owner, friendRow).andExpect(status().isNoContent());
        accept().andExpect(status().isNotFound());
        assertRow(friendRow, "LEFT", false);

        invite().andExpect(status().isOk());
        accept().andExpect(status().isOk());
        assertRow(friendRow, "JOINED", true);
    }

    @Test
    void 낸_지출이_있으면_낸_사람을_고쳐야_정산에서_뺀다() throws Exception {
        int nameOnly = nameOnly("민지");
        for (int row : List.of(nameOnly, friendRow)) {
            int expense = spend(row);
            if (row == friendRow) {
                exclude(owner, row).andExpect(status().isBadRequest());
                remove(owner, row).andExpect(status().isNoContent());
            }
            exclude(owner, row).andExpect(status().isConflict());
            jdbc.update("UPDATE expenses SET payer_id = ? WHERE id = ?", ownerRow, expense);
            long revision = revision();
            exclude(owner, row).andExpect(status().isNoContent());
            exclude(owner, row).andExpect(status().isNoContent());
            assertThat(revision()).isEqualTo(revision + 1);
        }
        assertRow(nameOnly, "NAME_ONLY", false);
        assertRow(friendRow, "LEFT", false);
        mvc.perform(get("/api/trips/" + trip + "/settlement").with(TestUsers.login(owner))).andExpect(status().isOk())
                .andExpect(content().json("{\"memberCount\":1}", JsonCompareMode.LENIENT));
    }

    @Test
    void 정산에서_빼기는_만든_사람만_한다() throws Exception {
        int id = nameOnly("민지");
        exclude(friend, id).andExpect(status().isForbidden());
        exclude(TestUsers.member(jdbc), id).andExpect(status().isNotFound());
        exclude(owner, ownerRow).andExpect(status().isBadRequest());
        assertRow(id, "NAME_ONLY", true);
    }

    @Test
    void 다른_여행의_일행과_지운_여행은_404다() throws Exception {
        int other = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('다른 여행', '2027-01-30', 1)"
                + " RETURNING id", Integer.class);
        int row = jdbc.queryForObject("INSERT INTO trip_members (trip_id, name, status) VALUES (?, '남', 'NAME_ONLY')"
                + " RETURNING id", Integer.class, other);
        remove(owner, row).andExpect(status().isNotFound());
        exclude(owner, row).andExpect(status().isNotFound());

        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        add(owner, "\"민지\"").andExpect(status().isNotFound());
        remove(owner, friendRow).andExpect(status().isNotFound());
        exclude(owner, friendRow).andExpect(status().isNotFound());
    }

    /** 지출 API로 진짜 저장하는 동안 뺀다. 빠지면 낸 사람이 정산 인원에 없어서 계산할 수 없다. 끝나면 지운다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 지출이_저장되는_동안_그_사람을_빼지_않는다() throws Exception {
        try {
            int id = nameOnly("민지");
            during(() -> spendByApi(id), () -> exclude(owner, id).andExpect(status().isConflict()));
            assertRow(id, "NAME_ONLY", true);
        } finally {
            clean();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 기다리는_사이에_내보내진_사람은_아무것도_바꾸지_못한다() throws Exception {
        try {
            during(() -> remove(owner, friendRow).andExpect(status().isNoContent()),
                    () -> add(friend, "\"민지\"").andExpect(status().isNotFound()));
            assertThat(count()).isEqualTo(2);
        } finally {
            clean();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 초대를_취소하는_동안_수락해도_들어오지_못한다() throws Exception {
        try {
            remove(friend, friendRow);
            invite().andExpect(status().isOk());
            during(() -> remove(owner, friendRow).andExpect(status().isNoContent()),
                    () -> accept().andExpect(status().isNotFound()));
            assertRow(friendRow, "LEFT", false);
        } finally {
            clean();
        }
    }

    /** 잠그지 않으면 한꺼번에 보내서 하루 한도를 넘을 수 있다. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 한꺼번에_틀린_코드를_적어도_하루_한도를_넘지_않는다() throws Exception {
        int other = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('다른 여행', '2027-01-30', 2)"
                + " RETURNING id", Integer.class);
        try {
            jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                    + " VALUES (?, ?, 'OWNER', 'JOINED', now(), gen_random_uuid())", other, owner);
            for (int i = 0; i < 9; i++) {
                invite(trip, "ZZZZ9999").andExpect(status().isNotFound());
            }
            during(() -> invite(trip, "ZZZZ9999").andExpect(status().isNotFound()),
                    () -> invite(other, "ZZZZ9999").andExpect(status().isTooManyRequests()));
        } finally {
            jdbc.update("DELETE FROM trips WHERE id = ?", other);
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

    private ResultActions add(int user, String name) throws Exception {
        return mvc.perform(post(url("")).with(TestUsers.login(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":" + name + "}"));
    }

    private ResultActions remove(int user, int row) throws Exception {
        return mvc.perform(delete(url("/" + row)).with(TestUsers.login(user)).with(csrf()));
    }

    private ResultActions exclude(int user, int row) throws Exception {
        return mvc.perform(delete(url("/" + row + "/settlement")).with(TestUsers.login(user)).with(csrf()));
    }

    private ResultActions invite() throws Exception {
        jdbc.update("UPDATE users SET friend_code = 'ABCD2345' WHERE id = ?", friend);
        return invite(trip, "ABCD2345");
    }

    private ResultActions invite(int trip, String code) throws Exception {
        return mvc.perform(post("/api/trips/" + trip + "/invites").with(TestUsers.login(owner)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"));
    }

    private ResultActions accept() throws Exception {
        return mvc.perform(post("/api/trips/" + trip + "/invites/me/accept").with(TestUsers.login(friend)).with(csrf()));
    }

    private void spendByApi(int payer) throws Exception {
        mvc.perform(post("/api/trips/" + trip + "/expenses").with(TestUsers.login(owner)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"점심\",\"amount\":9000,\"payerId\":" + payer + "}"))
                .andExpect(status().isCreated());
    }

    private int spend(int payer) {
        return jdbc.queryForObject("INSERT INTO expenses (trip_id, name, amount, payer_id, created_by)"
                + " VALUES (?, '점심', 9000, ?, ?) RETURNING id", Integer.class, trip, payer, ownerRow);
    }

    private void assertRow(int row, String status, boolean inSettlement) {
        assertThat(jdbc.queryForMap("SELECT status, in_settlement FROM trip_members WHERE id = ?", row))
                .isEqualTo(Map.of("status", status, "in_settlement", inSettlement));
    }

    private int count() {
        return jdbc.queryForObject("SELECT count(*) FROM trip_members WHERE trip_id = ?", Integer.class, trip);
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
