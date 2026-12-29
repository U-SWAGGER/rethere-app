package com.rethere.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.TestPlaces;
import com.rethere.user.TestUsers;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 촬영지 찾기 요청과 처리. 작품, 장면, 장소는 모두 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class PlaceRequestTest {

    private static final String BODY = "{\"workTitle\":\"지어낸 드라마\",\"episode\":\"3화\",\"scene\":\"가짜 돌담길\"}";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int admin;
    int me;
    int other;

    @BeforeEach
    void 사람() {
        admin = TestUsers.admin(jdbc);
        me = TestUsers.member(jdbc);
        other = TestUsers.member(jdbc);
    }

    @Test
    void 가입한_사람만_보내고_관리자만_처리한다() throws Exception {
        int id = request(me, BODY);
        mvc.perform(get("/api/requests")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/requests").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/requests").with(TestUsers.login(me))).andExpect(status().isForbidden());
        send(me, "/api/admin/requests/" + id + "/search", "").andExpect(status().isForbidden());
    }

    @Test
    void 띄어쓰기만_다른_요청은_하나로_합치고_한_사람은_한_번만_센다() throws Exception {
        int id = request(me, BODY);
        request(me, BODY);
        request(other, "{\"workTitle\":\"지어낸드라마 \",\"episode\":\"3 화\",\"scene\":\"가짜돌담길\",\"link\":\"https://example.com/a\"}");

        List<Map<String, Object>> all = read(admin, "/api/admin/requests");
        assertThat(all).hasSize(1);
        assertThat(all.getFirst()).containsEntry("id", id).containsEntry("waiting", 2)
                .containsEntry("workTitle", "지어낸 드라마").containsEntry("link", "https://example.com/a");
    }

    @Test
    void 관리자가_보기_전의_글은_다른_회원에게_보이지_않고_기다릴_수도_없다() throws Exception {
        int id = request(me, "{\"workTitle\":\"지어낸 드라마\",\"scene\":\"가짜 돌담길\",\"link\":\"https://example.com/a\"}");
        assertThat(read(other, "/api/requests")).isEmpty();
        send(other, "/api/requests/" + id + "/wait", "").andExpect(status().isNotFound());

        act(id, "search", "").andExpect(status().isNoContent());

        assertThat(read(other, "/api/requests")).singleElement().satisfies(r -> assertThat(r)
                .containsOnlyKeys("id", "workTitle", "episode", "scene", "waiting", "mine")
                .containsEntry("waiting", 1).containsEntry("mine", false));
        for (int i = 0; i < 2; i++) {
            send(other, "/api/requests/" + id + "/wait", "").andExpect(status().isNoContent());
        }
        assertThat(read(other, "/api/requests").getFirst()).containsEntry("waiting", 2).containsEntry("mine", true);
    }

    @Test
    void 올리면_기다리던_모두에게_알리고_내_정보에서_장소로_간다() throws Exception {
        int id = searching();
        send(other, "/api/requests/" + id + "/wait", "").andExpect(status().isNoContent());
        int place = TestPlaces.place(jdbc, "보임");

        act(id, "done", "{\"placeId\":" + place + "}").andExpect(status().isNoContent());

        for (int user : new int[] {me, other}) {
            assertThat(inbox(user)).singleElement().satisfies(n -> assertThat(n)
                    .containsEntry("type", "REQUEST_DONE").containsEntry("targetId", place)
                    .containsEntry("title", "지어낸 장소"));
            assertThat(read(user, "/api/me/requests").getFirst()).containsEntry("status", "DONE")
                    .containsEntry("placeId", place);
        }
        assertThat(read(admin, "/api/admin/requests")).isEmpty();
        assertThat(read(other, "/api/requests")).isEmpty();
        act(id, "close", "{\"reason\":\"HOME\"}").andExpect(status().isConflict());
        // 끝난 뒤에 똑같이 보내면 새 요청이다
        assertThat(request(me, BODY)).isNotEqualTo(id);
    }

    @Test
    void 올린_뒤에_숨긴_장소는_알림과_내_정보에_나오지_않는다() throws Exception {
        int id = searching();
        int place = TestPlaces.place(jdbc, "보임");
        act(id, "done", "{\"placeId\":" + place + "}").andExpect(status().isNoContent());

        assertThat(inbox(me)).hasSize(1);
        jdbc.update("UPDATE places SET visibility = '숨김' WHERE id = ?", place);

        assertThat(inbox(me)).isEmpty();
        assertThat(read(me, "/api/me/requests").getFirst()).containsEntry("placeId", null);
    }

    @Test
    void 숨긴_장소와_없는_장소로는_끝낼_수_없다() throws Exception {
        int id = searching();
        for (String place : List.of("null", "-1", String.valueOf(TestPlaces.place(jdbc, "숨김")))) {
            act(id, "done", "{\"placeId\":" + place + "}").andExpect(status().isBadRequest());
        }
        assertThat(inbox(me)).isEmpty();
    }

    @Test
    void 사는_집이면_닫고_까닭을_알린다() throws Exception {
        int id = request(me, BODY);
        act(id, "close", "{\"reason\":\"없는 까닭\"}").andExpect(status().isBadRequest());

        act(id, "close", "{\"reason\":\"HOME\"}").andExpect(status().isNoContent());

        assertThat(inbox(me).getFirst()).containsEntry("type", "REQUEST_CLOSED")
                .containsEntry("title", "지어낸 드라마");
        assertThat(read(me, "/api/me/requests").getFirst()).containsEntry("status", "CLOSED")
                .containsEntry("closeReason", "HOME");
        assertThat(read(other, "/api/me/requests")).isEmpty();
    }

    @Test
    void 말만_다른_요청을_합치면_기다리는_사람이_옮겨지고_한_번만_세어진다() throws Exception {
        int into = request(me, BODY);
        int from = request(me, "{\"workTitle\":\"지어낸 드라마\",\"scene\":\"돌담 옆 길\"}");
        request(other, "{\"workTitle\":\"지어낸 드라마\",\"scene\":\"돌담 옆 길\"}");
        act(from, "merge", "{\"into\":" + from + "}").andExpect(status().isBadRequest());
        act(from, "merge", "{\"into\":-1}").andExpect(status().isNotFound());

        act(from, "merge", "{\"into\":" + into + "}").andExpect(status().isNoContent());

        assertThat(read(admin, "/api/admin/requests")).singleElement().satisfies(r -> assertThat(r)
                .containsEntry("id", into).containsEntry("waiting", 2));
        assertThat(read(other, "/api/me/requests")).extracting(r -> r.get("id")).containsExactly(into);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"scene\":\"가짜\"}", "{\"workTitle\":\"가짜\"}", "{\"workTitle\":\" \",\"scene\":\"가짜\"}",
        "{\"workTitle\":1,\"scene\":\"가짜\"}", "{\"workTitle\":\"가짜\",\"scene\":\"가짜\",\"link\":\"javascript:alert(1)\"}",
        "{\"workTitle\":\"가짜\",\"scene\":\"가짜\",\"link\":\"https://a b\"}"
    })
    void 잘못된_값은_400이다(String body) throws Exception {
        send(me, "/api/requests", body).andExpect(status().isBadRequest());
        send(me, "/api/requests", "{\"workTitle\":\"가짜\",\"scene\":\"" + "가".repeat(101) + "\"}")
                .andExpect(status().isBadRequest());
        assertThat(read(me, "/api/me/requests")).isEmpty();
    }

    @Test
    void 기다리기만_하면_하루에_보낼_수가_줄지_않는다() throws Exception {
        int id = searching();
        send(other, "/api/requests/" + id + "/wait", "").andExpect(status().isNoContent());
        for (int i = 0; i < PlaceRequestController.DAILY_MAX; i++) {
            request(other, "{\"workTitle\":\"가짜 " + i + "\",\"scene\":\"가짜\"}");
        }
        send(other, "/api/requests", "{\"workTitle\":\"가짜 더\",\"scene\":\"가짜\"}").andExpect(status().isTooManyRequests());
    }

    @Test
    void 하루에_열_건까지_보낸다() throws Exception {
        for (int i = 0; i < PlaceRequestController.DAILY_MAX; i++) {
            request(me, "{\"workTitle\":\"가짜 " + i + "\",\"scene\":\"가짜\"}");
        }
        send(me, "/api/requests", BODY).andExpect(status().isTooManyRequests());
        // 저도 기다려요는 세지 않는다
        int id = request(other, "{\"workTitle\":\"남의 가짜\",\"scene\":\"가짜\"}");
        act(id, "search", "").andExpect(status().isNoContent());
        send(me, "/api/requests/" + id + "/wait", "").andExpect(status().isNoContent());
        // 이미 보낸 것을 또 보내는 것은 새로 세지 않는다
        send(me, "/api/requests", "{\"workTitle\":\"가짜 0\",\"scene\":\"가짜\"}").andExpect(status().isNoContent());
    }

    @Test
    void 탈퇴하면_나만_기다리던_요청은_지우고_함께_기다리던_요청은_남긴다() throws Exception {
        int alone = request(me, BODY);
        int together = request(me, "{\"workTitle\":\"다른 가짜\",\"scene\":\"가짜\"}");
        request(other, "{\"workTitle\":\"다른 가짜\",\"scene\":\"가짜\"}");

        mvc.perform(delete("/api/me").with(TestUsers.login(me)).with(csrf())).andExpect(status().isNoContent());

        assertThat(read(admin, "/api/admin/requests")).singleElement().satisfies(r -> assertThat(r)
                .containsEntry("id", together).containsEntry("waiting", 1));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_requests WHERE id = ?", Integer.class, alone)).isZero();
    }

    /** 시험은 한 트랜잭션이라 now()가 시작한 때에 멈춰 있다. 방금 넣은 알림도 온 것으로 보이게 맞춘다. */
    private List<Map<String, Object>> inbox(int user) throws Exception {
        jdbc.update("UPDATE notifications SET send_at = now() WHERE user_id = ?", user);
        return read(user, "/api/notifications");
    }

    private int searching() throws Exception {
        int id = request(me, BODY);
        act(id, "search", "").andExpect(status().isNoContent());
        return id;
    }

    /** 보내고, 이 사람이 기다리는 요청 가운데 가장 늦게 생긴 것의 번호를 준다. */
    private int request(int user, String body) throws Exception {
        send(user, "/api/requests", body).andExpect(status().isNoContent());
        return jdbc.queryForObject("SELECT max(request_id) FROM place_request_waiters WHERE user_id = ?", Integer.class,
                user);
    }

    private ResultActions act(int id, String action, String body) throws Exception {
        return send(admin, "/api/admin/requests/" + id + "/" + action, body);
    }

    private ResultActions send(int user, String url, String body) throws Exception {
        return mvc.perform(post(url).with(TestUsers.login(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private List<Map<String, Object>> read(int user, String url) throws Exception {
        return JsonPath.read(mvc.perform(get(url).with(TestUsers.login(user))).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8), "$");
    }
}
