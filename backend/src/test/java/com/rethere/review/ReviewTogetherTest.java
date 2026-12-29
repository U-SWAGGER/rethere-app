package com.rethere.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 두 사람이 함께 저장할 때. 앞사람이 저장을 끝내기 전에 뒷사람을 보내고, 뒷사람이 기다리는 것을 본 다음에 끝낸다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ReviewTogetherTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transaction;

    int place;
    int work;

    @BeforeEach
    void 장소() {
        place = TestPlaces.place(jdbc, "보임");
        work = TestPlaces.work(jdbc, "지어낸 작품", null);
        TestPlaces.appearance(jdbc, work, place, "보임");
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '있음', '자유', '모름')", place);
    }

    @Test
    void 두_사람이_함께_써도_마지막_확인일은_더_최근_날짜다() throws Exception {
        int one = TestUsers.member(jdbc);
        int two = TestUsers.member(jdbc);
        together(() -> send(one, post("/api/reviews"), body("2026-06-01", "SAME", "")),
                () -> send(two, post("/api/reviews"), body("2026-05-01", "SAME", "")));
        assertThat(jdbc.queryForObject("SELECT last_checked_on::text FROM place_status WHERE place_id = ?", String.class,
                place)).isEqualTo("2026-06-01");
    }

    @Test
    void 관리자가_처리하는_동안_글만_고쳐도_처리한_결과가_남는다() throws Exception {
        int writer = TestUsers.member(jdbc);
        int admin = TestUsers.admin(jdbc);
        int id = JsonPath.read(send(writer, post("/api/reviews"), body("2026-05-01", "GONE", "")).getContentAsString(), "$.id");
        int check = jdbc.queryForObject("SELECT id FROM status_checks WHERE review_id = ?", Integer.class, id);

        together(() -> send(admin, post("/api/admin/checks/" + check + "/resolve"), "{\"state\":\"통제\"}"),
                () -> send(writer, patch("/api/reviews/" + id), body("2026-05-01", "GONE", ",\"content\":\"글만 고침\"")));

        assertThat(jdbc.queryForMap("SELECT applied, handled FROM status_checks WHERE id = ?", check))
                .containsEntry("applied", true).containsEntry("handled", true);
    }

    private void together(Callable<MockHttpServletResponse> first, Callable<MockHttpServletResponse> second)
            throws Exception {
        try (var pool = Executors.newSingleThreadExecutor()) {
            Future<MockHttpServletResponse> waiting = transaction.execute(status -> {
                try {
                    assertThat(first.call().getStatus()).isBetween(200, 204);
                    Future<MockHttpServletResponse> sent = pool.submit(second);
                    waitForLock();
                    return sent;
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            assertThat(waiting.get(10, TimeUnit.SECONDS).getStatus()).isBetween(200, 204);
        }
    }

    private void waitForLock() throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            if (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) > 0) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("기다리는 잠금이 없다");
    }

    private MockHttpServletResponse send(int user, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body).with(TestUsers.login(user))
                .with(csrf())).andReturn().getResponse();
    }

    private String body(String date, String answer, String more) {
        return "{\"placeId\":%d,\"visitedOn\":\"%s\",\"rating\":4,\"status\":\"%s\",\"workIds\":[%d]%s}"
                .formatted(place, date, answer, work, more);
    }
}
