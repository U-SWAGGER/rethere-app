package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.user.TestUsers;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 메모의 글은 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class MemoTest {

    private static final String UMBRELLA = "{\"content\":\"우산 챙기기\"}";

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
    void 적은_순서로_보이고_적은_사람이_나온다() throws Exception {
        jdbc.update("UPDATE users SET nickname = '주희' WHERE id = ?", owner);
        jdbc.update("UPDATE users SET nickname = '현우' WHERE id = ?", friend);
        join(trip, friend, "MEMBER", "JOINED");
        send(owner, HttpMethod.GET, url(), "").andExpect(status().isOk()).andExpect(content().json("[]",
                JsonCompareMode.STRICT));

        int first = add(owner, "{\"content\":\"  우산 챙기기 \"}");
        int second = add(friend, "{\"content\":\"보조 배터리\"}");

        send(friend, HttpMethod.GET, url(), "").andExpect(status().isOk()).andExpect(content().json("""
                [{"id":%d,"content":"우산 챙기기","checked":false,"authorName":"주희"},
                 {"id":%d,"content":"보조 배터리","checked":false,"authorName":"현우"}]""".formatted(first, second),
                JsonCompareMode.STRICT));
    }

    @Test
    void 일행이면_남이_적은_것도_체크하고_고치고_지운다() throws Exception {
        int friendMember = join(trip, friend, "MEMBER", "JOINED");
        jdbc.update("UPDATE users SET nickname = '주희' WHERE id = ?", owner);
        int id = add(owner, UMBRELLA);
        jdbc.update("UPDATE trip_memos SET updated_at = '2020-01-01' WHERE id = ?", id);

        // 보낸 값만 바뀌고, 적은 사람은 그대로다
        send(friend, HttpMethod.PATCH, url(id), "{\"checked\":true}").andExpect(status().isOk())
                .andExpect(content().json("""
                        {"id":%d,"content":"우산 챙기기","checked":true,"authorName":"주희"}""".formatted(id),
                        JsonCompareMode.STRICT));
        assertThat(row(id)).containsEntry("created_by", me).containsEntry("updated_by", friendMember);
        assertThat(jdbc.queryForObject("SELECT updated_at > '2020-01-02' FROM trip_memos", Boolean.class)).isTrue();
        send(friend, HttpMethod.PATCH, url(id), "{\"content\":\"장갑 챙기기\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("장갑 챙기기")).andExpect(jsonPath("$.checked").value(true));
        send(owner, HttpMethod.PATCH, url(id), "{\"checked\":false}")
                .andExpect(jsonPath("$.content").value("장갑 챙기기")).andExpect(jsonPath("$.checked").value(false));

        send(friend, HttpMethod.DELETE, url(id), "").andExpect(status().isNoContent());
        assertThat(count()).isZero();
        send(friend, HttpMethod.DELETE, url(id), "").andExpect(status().isNotFound());
        send(friend, HttpMethod.PATCH, url(id), "{\"checked\":true}").andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"content\":null}", "{\"content\":\"  \"}", "{\"content\":\"\\u200b\"}",
            "{\"content\":\"가\\n나\"}", "{\"content\":\"\\ud83d\"}", "{\"content\":123}", "{\"content\":null,\"checked\":true}"})
    void 빈_메모나_여러_줄은_저장하지_않는다(String body) throws Exception {
        int id = add(owner, UMBRELLA);

        send(owner, HttpMethod.POST, url(), body).andExpect(status().isBadRequest());
        send(owner, HttpMethod.PATCH, url(id), body).andExpect(status().isBadRequest());

        assertThat(count()).isOne();
        assertThat(row(id)).containsEntry("content", "우산 챙기기").containsEntry("checked", false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"true\"", "1", "\"\"", "null", "[true]"})
    void 체크는_true나_false만_받는다(String checked) throws Exception {
        int id = add(owner, UMBRELLA);

        send(owner, HttpMethod.PATCH, url(id), "{\"content\":\"장갑\",\"checked\":" + checked + "}")
                .andExpect(status().isBadRequest());

        assertThat(row(id)).containsEntry("content", "우산 챙기기").containsEntry("checked", false);
    }

    @Test
    void 메모는_60자까지다() throws Exception {
        int id = add(owner, "{\"content\":\"" + "가".repeat(60) + "\"}");

        send(owner, HttpMethod.POST, url(), "{\"content\":\"" + "가".repeat(61) + "\"}")
                .andExpect(status().isBadRequest());
        send(owner, HttpMethod.PATCH, url(id), "{\"content\":\"" + "나".repeat(61) + "\"}")
                .andExpect(status().isBadRequest());
        assertThat(row(id)).containsEntry("content", "가".repeat(60));
    }

    @ParameterizedTest
    @ValueSource(strings = {"INVITED", "LEFT"})
    void 참여하지_않은_일행은_아무것도_할_수_없다(String status) throws Exception {
        int id = add(owner, UMBRELLA);
        join(trip, friend, "MEMBER", status);

        blocked(friend, id, 404);
    }

    @Test
    void 일행이_아니면_친구여도_관리자여도_아무것도_할_수_없다() throws Exception {
        int id = add(owner, UMBRELLA);
        jdbc.update("INSERT INTO friendships (requester_id, receiver_id, requested_at, accepted_at)"
                + " VALUES (?, ?, now(), now())", owner, friend);

        blocked(friend, id, 404);
        blocked(TestUsers.admin(jdbc), id, 404);
        blocked(TestUsers.notJoined(jdbc), id, 403);
        for (HttpMethod method : new HttpMethod[] {HttpMethod.GET, HttpMethod.POST}) {
            mvc.perform(json(method, url(), UMBRELLA).with(csrf())).andExpect(status().isUnauthorized());
        }
        for (HttpMethod method : new HttpMethod[] {HttpMethod.PATCH, HttpMethod.DELETE}) {
            mvc.perform(json(method, url(id), UMBRELLA).with(csrf())).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void 지운_여행의_메모는_만든_사람도_볼_수_없다() throws Exception {
        int id = add(owner, UMBRELLA);
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);

        blocked(owner, id, 404);
    }

    @Test
    void 다른_여행의_주소로는_보거나_고치거나_지울_수_없다() throws Exception {
        int id = add(owner, UMBRELLA);
        int other = newTrip();
        join(other, owner, "OWNER", "JOINED");
        String wrong = "/api/trips/" + other + "/memos";

        send(owner, HttpMethod.GET, wrong, "").andExpect(content().json("[]", JsonCompareMode.STRICT));
        send(owner, HttpMethod.PATCH, wrong + "/" + id, "{\"checked\":true}").andExpect(status().isNotFound());
        send(owner, HttpMethod.DELETE, wrong + "/" + id, "").andExpect(status().isNotFound());
        assertThat(row(id)).containsEntry("checked", false);
    }

    @Test
    void CSRF_토큰이_없으면_바꿀_수_없다() throws Exception {
        int id = add(owner, UMBRELLA);
        var login = TestUsers.login(owner);

        mvc.perform(json(HttpMethod.POST, url(), UMBRELLA).with(login)).andExpect(status().isForbidden());
        mvc.perform(json(HttpMethod.PATCH, url(id), "{\"checked\":true}").with(login))
                .andExpect(status().isForbidden());
        mvc.perform(json(HttpMethod.DELETE, url(id), "").with(login)).andExpect(status().isForbidden());
        assertThat(count()).isOne();
        assertThat(row(id)).containsEntry("checked", false);
    }

    @Test
    void 적은_사람이_탈퇴해도_메모는_남는다() throws Exception {
        int friendMember = join(trip, friend, "MEMBER", "JOINED");
        add(friend, UMBRELLA);
        jdbc.update("UPDATE trip_members SET status = 'LEFT', user_id = NULL, record_key = NULL WHERE id = ?",
                friendMember);

        send(owner, HttpMethod.GET, url(), "").andExpect(jsonPath("$[0].content").value("우산 챙기기"))
                .andExpect(jsonPath("$[0].authorName").value("탈퇴한 일행"));
    }

    @Test
    void 여행을_완전히_지우면_메모도_지워진다() throws Exception {
        add(owner, UMBRELLA);

        assertThat(jdbc.update("DELETE FROM trips WHERE id = ?", trip)).isOne();

        assertThat(count()).isZero();
    }

    /** 시험이 트랜잭션 하나로 묶이면 잠금이 보이지 않는다. 진짜로 저장하고 끝나면 지운다. */
    @ParameterizedTest
    @ValueSource(strings = {"POST", "PATCH", "DELETE"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 여행의_줄을_메모와_일행보다_먼저_잠근다(String method) throws Exception {
        try {
            join(trip, friend, "MEMBER", "JOINED");
            int id = add(owner, UMBRELLA);

            // 여행에서 기다리는 동안 일행과 메모를 잠글 수 있어야, 일행을 이을 때 서로 기다리다 멈추지 않는다
            whileTripIsHeld(() -> { }, () -> write(method, friend, id).andExpect(status().is2xxSuccessful()), () -> {
                jdbc.queryForList("SELECT id FROM trip_members WHERE trip_id = ? FOR UPDATE NOWAIT", trip);
                jdbc.queryForList("SELECT id FROM trip_memos WHERE id = ? FOR UPDATE NOWAIT", id);
            });
        } finally {
            clean();
        }
    }

    @ParameterizedTest
    @CsvSource({"POST, 내보냄", "PATCH, 내보냄", "DELETE, 내보냄", "POST, 지움", "PATCH, 지움", "DELETE, 지움",
            "POST, 완전히 지움", "PATCH, 완전히 지움", "DELETE, 완전히 지움"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 기다리는_사이에_권한이_없어지면_저장하지_않는다(String method, String change) throws Exception {
        try {
            int member = join(trip, friend, "MEMBER", "JOINED");
            int id = add(owner, UMBRELLA);
            Map<String, Object> before = row(id);

            whileTripIsHeld(() -> {
                switch (change) {
                    case "내보냄" -> jdbc.update("UPDATE trip_members SET status = 'LEFT' WHERE id = ?", member);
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
    void 트랜잭션_없이_여행을_잠글_수_없다() {
        try {
            assertThatThrownBy(() -> lock.requireMember(trip)).isInstanceOf(IllegalTransactionStateException.class);
        } finally {
            clean();
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    /** 여행의 줄을 잠그고 first를 한 다음 request를 보낸다. request가 기다릴 때 check를 하고 저장한다. */
    private void whileTripIsHeld(Step first, Step request, Step check) throws Exception {
        var sent = new CompletableFuture<Void>();
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            try {
                jdbc.queryForList("SELECT id FROM trips WHERE id = ? FOR NO KEY UPDATE", trip);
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
                check.run();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        sent.get(10, TimeUnit.SECONDS);
    }

    /** id는 POST에서 쓰지 않는다. */
    private ResultActions write(String method, int user, int id) throws Exception {
        return send(user, HttpMethod.valueOf(method), method.equals("POST") ? url() : url(id), UMBRELLA);
    }

    private void clean() {
        jdbc.update("DELETE FROM trips WHERE id = ?", trip);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", owner, friend);
    }

    private void blocked(int user, int id, int status) throws Exception {
        Map<String, Object> before = row(id);
        send(user, HttpMethod.GET, url(), "").andExpect(status().is(status));
        send(user, HttpMethod.POST, url(), UMBRELLA).andExpect(status().is(status));
        send(user, HttpMethod.PATCH, url(id), "{\"checked\":true}").andExpect(status().is(status));
        send(user, HttpMethod.DELETE, url(id), "").andExpect(status().is(status));
        assertThat(count()).isOne();
        assertThat(row(id)).isEqualTo(before);
    }

    private int add(int user, String body) throws Exception {
        return JsonPath.read(send(user, HttpMethod.POST, url(), body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions send(int user, HttpMethod method, String url, String body) throws Exception {
        return mvc.perform(json(method, url, body).with(TestUsers.login(user)).with(csrf()));
    }

    private static MockHttpServletRequestBuilder json(HttpMethod method, String url, String body) {
        return MockMvcRequestBuilders.request(method, url).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private String url() {
        return "/api/trips/" + trip + "/memos";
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

    private Map<String, Object> row(int id) {
        return jdbc.queryForMap("SELECT * FROM trip_memos WHERE id = ?", id);
    }

    private int count() {
        return jdbc.queryForObject("SELECT count(*) FROM trip_memos", Integer.class);
    }
}
