package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.CopiedDb;
import com.rethere.user.TestUsers;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * 연결은 진짜 서버에 열어서 본다. 저장이 끝나야 보내므로 시험을 트랜잭션으로 묶지 않고, 끝나면 만든 것을 지운다.
 * 이름은 지어낸 것이다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class TripEventsTest {

    private static final String CHANGED = "data: changed";
    private static final String CLOSED = "끊김";

    /** 이 시험의 서버에만 있다. X-Test-User에 적은 사용자의 세션을 만든다. */
    @TestConfiguration
    static class TestLogin {
        @Bean
        FilterRegistrationBean<Filter> testLogin() {
            var filter = new FilterRegistrationBean<Filter>((request, response, chain) -> {
                var http = (HttpServletRequest) request;
                String user = http.getHeader("X-Test-User");
                if (user != null) {
                    http.getSession().setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                            new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(user, null, List.of())));
                }
                chain.doFilter(request, response);
            });
            filter.setOrder(Ordered.HIGHEST_PRECEDENCE);
            return filter;
        }
    }

    @Container
    @ServiceConnection
    static final CopiedDb DB = new CopiedDb();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    TripEvents events;

    @Autowired
    MeterRegistry meters;

    @LocalServerPort
    int port;

    final HttpClient client = HttpClient.newHttpClient();
    int owner;
    int friend;
    int trip;

    @BeforeEach
    void 두_사람의_여행() {
        owner = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        trip = newTrip();
        join(trip, owner, "OWNER", "JOINED");
        join(trip, friend, "MEMBER", "JOINED");
    }

    @AfterEach
    void 지우기() {
        client.shutdownNow();
        jdbc.update("DELETE FROM trips");
        jdbc.update("DELETE FROM users");
    }

    @Test
    void 더하기_고치기_순서_바꾸기_빼기를_일행에게_알린다() throws Exception {
        var lines = open(friend, trip);
        String body = as(owner, post(url("/places")), "{\"name\":\"점심\",\"kind\":\"MEAL\",\"day\":1}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String place = url("/places/" + JsonPath.read(body, "$.id"));
        next(lines, CHANGED);
        as(owner, patch(place), "{\"memo\":\"창가 자리\"}").andExpect(status().isOk());
        next(lines, CHANGED);
        as(owner, patch(place), "{\"order\":1}").andExpect(status().isOk());
        next(lines, CHANGED);
        as(owner, patch(url("")), "{\"title\":\"새 이름\",\"startDate\":\"2027-02-01\"}").andExpect(status().isOk());
        next(lines, CHANGED);
        as(owner, delete(place), "").andExpect(status().isNoContent());
        next(lines, CHANGED);
        assertThat(lines).isEmpty();
        // 다섯 번 고쳤다. 읽지 않았어도 합치지 않고, 고친 사람에게는 가지 않는다
        assertThat(jdbc.queryForList("SELECT user_id FROM notifications WHERE type = 'TRIP_EDITED' AND actor_id = ?"
                + " AND target_id = ?", Integer.class, owner, trip)).hasSize(5).containsOnly(friend);
    }

    @Test
    void 저장하지_않았으면_알리지_않는다() throws Exception {
        var lines = open(friend, trip);
        as(owner, post(url("/places")), "{\"name\":\"\",\"kind\":\"MEAL\"}").andExpect(status().isBadRequest());
        as(owner, delete(url("/places/1")), "").andExpect(status().isNotFound());
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            events.changed(trip);
            tx.setRollbackOnly();
        });
        assertThat(lines.poll(500, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void 저장이_끝난_뒤에_알린다() throws Exception {
        var lines = open(friend, trip);
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            events.changed(trip);
            try {
                assertThat(lines.poll(500, TimeUnit.MILLISECONDS)).isNull();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });
        next(lines, CHANGED);
    }

    @Test
    void 다른_여행의_일행에게는_가지_않는다() throws Exception {
        int other = newTrip();
        join(other, friend, "OWNER", "JOINED");
        var lines = open(friend, other);
        events.changed(trip);
        events.changed(other);
        next(lines, CHANGED);
        assertThat(lines.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void 일행이_아니면_연결되지_않는다() throws Exception {
        assertThat(connect(null, trip).statusCode()).isEqualTo(401);
        assertThat(connect(TestUsers.notJoined(jdbc), trip).statusCode()).isEqualTo(403);
        assertThat(connect(TestUsers.member(jdbc), trip).statusCode()).isEqualTo(404);
        assertThat(connect(TestUsers.admin(jdbc), trip).statusCode()).isEqualTo(404);
        for (String status : List.of("INVITED", "LEFT")) {
            jdbc.update("UPDATE trip_members SET status = ? WHERE user_id = ?", status, friend);
            assertThat(connect(friend, trip).statusCode()).isEqualTo(404);
        }
    }

    @Test
    void 내보내면_그_사람의_연결만_바로_끊긴다() throws Exception {
        var kicked = open(friend, trip);
        var stays = open(owner, trip);
        int row = jdbc.queryForObject("SELECT id FROM trip_members WHERE user_id = ?", Integer.class, friend);
        as(owner, delete(url("/members/" + row)), "").andExpect(status().isNoContent());
        // 바뀌었다는 신호도 받지 못하고 끊긴다
        next(kicked, CLOSED);
        next(stays, CHANGED);
        events.changed(trip);
        next(stays, CHANGED);
        assertThat(connect(friend, trip).statusCode()).isEqualTo(404);
    }

    @Test
    void 스스로_나가도_끊긴다() throws Exception {
        var lines = open(friend, trip);
        int row = jdbc.queryForObject("SELECT id FROM trip_members WHERE user_id = ?", Integer.class, friend);
        as(friend, delete(url("/members/" + row)), "").andExpect(status().isNoContent());
        next(lines, CLOSED);
    }

    @Test
    void 여행을_지우면_모두_끊긴다() throws Exception {
        var lines = List.of(open(friend, trip), open(owner, trip));
        as(owner, delete(url("")), "").andExpect(status().isNoContent());
        for (var each : lines) {
            next(each, CLOSED);
        }
    }

    @Test
    void 서버가_꺼질_때_연결을_끊고_마저_저장하는_요청은_성공한다() throws Exception {
        var lines = open(friend, trip);
        events.close();
        next(lines, CLOSED);
        as(owner, post(url("/places")), "{\"name\":\"점심\",\"kind\":\"MEAL\"}").andExpect(status().isCreated());
    }

    @Test
    void 신호를_보낼_때_탈퇴한_사람의_연결을_끊는다() throws Exception {
        var lines = open(friend, trip);
        jdbc.update("UPDATE trip_members SET user_id = NULL, record_key = NULL, status = 'LEFT' WHERE user_id = ?", friend);
        events.keepAlive();
        next(lines, CLOSED);
    }

    @Test
    void 신호를_보낼_때_정지한_사람의_연결을_끊는다() throws Exception {
        var lines = open(friend, trip);
        jdbc.update("UPDATE users SET blocked_at = now(), blocked_reason = '지어낸 까닭' WHERE id = ?", friend);
        events.keepAlive();
        next(lines, CLOSED);
    }

    @Test
    void 열려_있는_연결의_수를_센다() throws Exception {
        var connections = meters.get("rethere.trip.events.connections").gauge();
        // 앞의 시험이 닫은 연결은 다음에 보낼 때 정리된다
        Awaitility.await().until(() -> {
            events.close();
            return connections.value() == 0;
        });
        open(friend, trip);
        open(owner, trip);
        assertThat(connections.value()).isEqualTo(2);
        events.close();
        Awaitility.await().until(() -> connections.value() == 0);
    }

    /** 보내는 일은 다른 스레드가 한다. 실패했을 때 어느 요청이었는지 알 수 있어야 한다 (docs/22). */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void 알리지_못하면_고친_요청의_번호로_남는다(CapturedOutput output) throws Exception {
        open(friend, trip);
        jdbc.execute("ALTER TABLE trip_members RENAME TO trip_members_away");
        try {
            MDC.put("requestId", "jieonaen-request");
            events.changed(trip);
            Awaitility.await().until(() -> output.getAll().contains("일정이 바뀐 것을 알리지 못했다"));
        } finally {
            MDC.remove("requestId");
            jdbc.execute("ALTER TABLE trip_members_away RENAME TO trip_members");
        }
        assertThat(output.getAll().lines().filter(line -> line.contains("일정이 바뀐 것을 알리지 못했다")))
                .singleElement().asString().contains("jieonaen-request");
    }

    /** 주석(":"으로 시작하는 줄)이면 화면의 코드가 볼 수 없어서 끊긴 것을 알지 못한다. */
    @Test
    void 살아_있다는_신호는_화면이_볼_수_있는_모양이다() throws Exception {
        try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(connect(friend, trip).body()))) {
            events.keepAlive();
            var lines = reader.lines().filter(line -> !line.isEmpty()).limit(3).map(line -> line.replace(" ", "")).toList();
            assertThat(lines).containsExactly(":connected", "event:alive", "data:alive");
        }
    }

    private String url(String path) {
        return "/api/trips/" + trip + path;
    }

    private ResultActions as(int user, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private HttpResponse<InputStream> connect(Integer user, int trip) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/trips/" + trip + "/events"));
        if (user != null) {
            request.header("X-Test-User", user.toString());
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
    }

    /** 연결하고, 받은 줄을 차례로 담는다. 빈 줄과 20초마다 오는 "alive"는 담지 않는다. */
    private BlockingQueue<String> open(int user, int trip) throws Exception {
        var response = connect(user, trip);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElseThrow()).startsWith("text/event-stream");
        var lines = new LinkedBlockingQueue<String>();
        Thread.startVirtualThread(() -> {
            try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(response.body()))) {
                reader.lines().filter(line -> !line.isEmpty() && !line.contains("alive")).forEach(lines::add);
                lines.add(CLOSED);
            } catch (Exception e) {
                lines.add("오류로 끊김: " + e);
            }
        });
        next(lines, ":connected");
        return lines;
    }

    private static void next(BlockingQueue<String> lines, String expected) throws InterruptedException {
        assertThat(lines.poll(5, TimeUnit.SECONDS)).isEqualTo(expected);
    }

    private int newTrip() {
        return jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-30', 2)"
                + " RETURNING id", Integer.class);
    }

    private void join(int trip, int user, String role, String status) {
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, now(), gen_random_uuid())", trip, user, role, status);
    }
}
