package com.rethere.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.user.TestUsers;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 새 소식(#198). 소식은 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class NewsTest {

    // 한국 시각으로 낮 12시. 알림함은 지난 것만 보여주므로 지난 날로 둔다
    private static final Instant NOON = Instant.parse("2026-03-10T03:00:00Z");
    private static final String NEWS = "{\"title\":\"지어낸 소식\",\"note\":\"지어낸 설명\",\"path\":\"/works/7\"}";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @MockitoBean
    Clock clock;

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int admin;
    int me;
    int other;

    @BeforeEach
    void 관리자와_두_사람() {
        at(NOON);
        admin = TestUsers.admin(jdbc);
        me = TestUsers.member(jdbc);
        other = TestUsers.member(jdbc);
    }

    @Test
    void 동의한_사람에게만_가고_알림함에서_제목과_설명과_주소를_본다() throws Exception {
        news(me, true);
        // 다른 설정만 바꾼 사람과 동의했다가 끈 사람에게는 가지 않는다
        change(other, "{\"tripEdited\":true}").andExpect(status().isNoContent());
        news(admin, true);
        news(admin, false);

        send(admin, NEWS).andExpect(status().isOk()).andExpect(jsonPath("$.people").value(1));

        assertThat(sentTo()).containsExactly(me);
        inbox(me).andExpect(jsonPath("$[0].type").value("NEWS")).andExpect(jsonPath("$[0].title").value("지어낸 소식"))
                .andExpect(jsonPath("$[0].note").value("지어낸 설명")).andExpect(jsonPath("$[0].path").value("/works/7"));
        mvc.perform(get("/api/admin/news").with(TestUsers.login(admin))).andExpect(jsonPath("$.agreed").value(1))
                .andExpect(jsonPath("$.sent", hasSize(1))).andExpect(jsonPath("$.sent[0].people").value(1));
    }

    @Test
    void 처음에는_꺼져_있고_켜면_동의한_때가_남고_끄면_지워진다() throws Exception {
        settings(me).andExpect(jsonPath("$.newsAgreedAt").value(nullValue()))
                .andExpect(jsonPath("$.reviewRequest").value(true));

        news(me, true);
        at(NOON.plusSeconds(60));
        news(me, true);
        // 다른 설정을 바꿔도 동의는 그대로다
        change(me, "{\"tripEdited\":false}").andExpect(status().isNoContent());
        settings(me).andExpect(jsonPath("$.newsAgreedAt").value("2026-03-10T03:00:00Z"))
                .andExpect(jsonPath("$.tripEdited").value(false));
        // 두 번 켜도 결과는 한 번만 알린다
        inbox(me).andExpect(jsonPath("$[*].type", contains("NEWS_AGREED")));

        news(me, false);
        settings(me).andExpect(jsonPath("$.newsAgreedAt").value(nullValue())).andExpect(jsonPath("$.tripEdited").value(false));
        assertThat(jdbc.queryForObject("SELECT news_agreed_at IS NULL FROM notification_settings WHERE user_id = ?",
                Boolean.class, me)).isTrue();
        inbox(other).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void 끄면_새로_가지_않고_이미_온_것은_남는다() throws Exception {
        news(me, true);
        news(other, true);
        send(admin, NEWS).andExpect(status().isOk());
        news(me, false);
        send(admin, NEWS.replace("지어낸 소식", "다음 소식")).andExpect(status().isOk());
        assertThat(sentTo()).containsExactlyInAnyOrder(me, other, other);
    }

    @Test
    void 동의한_지_이_년이_지나면_다시_켤_때까지_가지_않는다() throws Exception {
        news(me, true);
        at(Instant.parse("2028-03-10T02:59:00Z"));
        settings(me).andExpect(jsonPath("$.newsAgreedAt").value("2026-03-10T03:00:00Z"));

        at(Instant.parse("2028-03-10T03:01:00Z"));
        settings(me).andExpect(jsonPath("$.newsAgreedAt").value(nullValue()));
        send(admin, NEWS).andExpect(status().isConflict());

        news(me, true);
        settings(me).andExpect(jsonPath("$.newsAgreedAt").value("2028-03-10T03:01:00Z"));
        send(admin, NEWS).andExpect(status().isOk());
    }

    @Test
    void 같은_소식은_두_번_가지_않는다() throws Exception {
        news(me, true);
        send(admin, NEWS).andExpect(status().isOk());
        at(NOON.plusSeconds(60));
        send(admin, NEWS).andExpect(status().isConflict());
        send(admin, NEWS.replace("지어낸 소식", " 지어낸 소식 ")).andExpect(status().isConflict());
        assertThat(sentTo()).containsExactly(me);
    }

    @ParameterizedTest
    @CsvSource({"2026-03-10T11:59:59Z,200", "2026-03-10T12:00:00Z,409", "2026-03-10T22:59:59Z,409", "2026-03-10T23:00:00Z,200"})
    void 밤_아홉_시부터_아침_여덟_시까지는_보내지_않는다(Instant now, int expected) throws Exception {
        news(me, true);
        at(now);
        send(admin, NEWS).andExpect(status().is(expected));
        assertThat(sentTo()).hasSize(expected == 200 ? 1 : 0);
    }

    @Test
    void 관리자만_보내고_본다() throws Exception {
        news(me, true);
        send(me, NEWS).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/news").with(TestUsers.login(me))).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/news").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(NEWS))
                .andExpect(status().isUnauthorized());
        assertThat(sentTo()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"title\":\" \",\"note\":\"가\",\"path\":\"/works\"}",
        "{\"title\":\"가\\n나\",\"note\":\"가\",\"path\":\"/works\"}", "{\"title\":\"가\",\"note\":\"가\",\"path\":\"works\"}",
        "{\"title\":\"가\",\"note\":\"가\",\"path\":\"//example.com\"}", "{\"title\":\"가\",\"note\":\"가\",\"path\":\"/\\\\example.com\"}",
        "{\"title\":\"가\",\"note\":\"가\",\"path\":\"https://example.com\"}", "{\"title\":\"가\",\"note\":\"가\",\"path\":\"/a b\"}"})
    void 쓸_수_없는_글이나_주소는_400이다(String body) throws Exception {
        news(me, true);
        send(admin, body).andExpect(status().isBadRequest());
        send(admin, NEWS.replace("지어낸 소식", "가".repeat(AdminNewsController.TITLE_MAX + 1))).andExpect(status().isBadRequest());
        assertThat(sentTo()).isEmpty();
    }

    private void at(Instant now) {
        when(clock.instant()).thenReturn(now);
    }

    private void news(int user, boolean on) throws Exception {
        change(user, "{\"news\":%b}".formatted(on)).andExpect(status().isNoContent());
    }

    private ResultActions change(int user, String body) throws Exception {
        return mvc.perform(patch("/api/me/notification-settings").with(TestUsers.login(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions settings(int user) throws Exception {
        return mvc.perform(get("/api/me/notification-settings").with(TestUsers.login(user))).andExpect(status().isOk());
    }

    private ResultActions inbox(int user) throws Exception {
        return mvc.perform(get("/api/notifications").with(TestUsers.login(user))).andExpect(status().isOk());
    }

    private ResultActions send(int user, String body) throws Exception {
        return mvc.perform(post("/api/admin/news").with(TestUsers.login(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private List<Integer> sentTo() {
        return jdbc.queryForList("SELECT user_id FROM notifications WHERE type = 'NEWS'", Integer.class);
    }
}
