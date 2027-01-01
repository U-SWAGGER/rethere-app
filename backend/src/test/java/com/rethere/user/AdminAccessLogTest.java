package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.SharedDb;
import com.rethere.TestPlaces;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** 관리자의 접속 기록 (docs/22 6장). 로그인은 SocialLoginTest, 지우는 때는 TrashCleanerTest가 본다. */
@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class AdminAccessLogTest {

    private static final String IP = "203.0.113.7";

    /** 회원이 누구인지 어디에서 나오나. */
    private enum Members { 주소, 답, 없음 }

    /**
     * 관리자 API 전부. 새로 만들면 여기에 적는다. 답에 회원의 번호나 이름이 나오거나 회원이 쓴 것을 처리하면 AdminAccess.members를 부르고
     * 아래에 시험을 더한다. 주소에 회원 번호가 있으면 이름을 {userId}로 적는다.
     */
    private static final Map<String, Members> APIS = Map.ofEntries(
            Map.entry("GET /api/admin/users", Members.답),
            Map.entry("POST /api/admin/users/{userId}/block", Members.주소),
            Map.entry("POST /api/admin/users/{userId}/unblock", Members.주소),
            Map.entry("DELETE /api/admin/users/{userId}", Members.주소),
            Map.entry("GET /api/admin/reports", Members.답),
            Map.entry("POST /api/admin/reports/{id}/resolve", Members.답),
            Map.entry("GET /api/admin/changes", Members.답),
            Map.entry("POST /api/admin/changes/{id}/undo", Members.없음),
            Map.entry("GET /api/admin/places", Members.없음),
            Map.entry("PATCH /api/admin/places/{id}", Members.없음),
            Map.entry("PUT /api/admin/places/{id}/location", Members.없음),
            // 회원이 쓴 글이 나오지만 누가 썼는지는 관리자에게도 주지 않는다. 기록에 적으면 알아낼 길이 생긴다
            Map.entry("GET /api/admin/checks", Members.없음),
            Map.entry("POST /api/admin/checks/{id}/resolve", Members.없음),
            Map.entry("GET /api/admin/requests", Members.없음),
            Map.entry("POST /api/admin/requests/{id}/search", Members.없음),
            Map.entry("POST /api/admin/requests/{id}/done", Members.없음),
            Map.entry("POST /api/admin/requests/{id}/close", Members.없음),
            Map.entry("POST /api/admin/requests/{id}/merge", Members.없음),
            Map.entry("GET /api/admin/news", Members.없음),
            Map.entry("POST /api/admin/news", Members.없음),
            Map.entry("GET /api/admin/visits", Members.없음));

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    int admin;
    int member;

    @BeforeEach
    void 사람() {
        admin = TestUsers.admin(jdbc);
        member = TestUsers.member(jdbc);
    }

    @Test
    void 새_관리자_API는_누구의_정보가_나오는지_정해야_한다() {
        var found = new TreeMap<String, Boolean>();
        mappings.getHandlerMethods().forEach((info, method) -> info.getPatternValues().stream()
                .filter(path -> path.startsWith("/api/admin"))
                .forEach(path -> info.getMethodsCondition().getMethods()
                        .forEach(m -> found.put(m + " " + path, path.contains("{userId}")))));

        assertThat(found.keySet()).as("새 관리자 API는 APIS에 적는다. 적는 법은 그 위에 있다")
                .containsExactlyInAnyOrderElementsOf(APIS.keySet());
        found.forEach((api, inPath) -> assertThat(APIS.get(api) == Members.주소).as(api).isEqualTo(inPath));
    }

    @Test
    void 계정을_찾으면_누가_언제_어디서_누구를_봤는지_남고_찾은_말은_남지_않는다() throws Exception {
        int other = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = '유일한이름' WHERE id IN (?, ?)", member, other);

        as(admin, get("/api/admin/users").param("q", "유일한이름")).andExpect(jsonPath("$.length()").value(2));

        assertThat(rows()).containsExactly("GET /api/admin/users null", "GET /api/admin/users " + member,
                "GET /api/admin/users " + other);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_access_logs WHERE admin_id = ? AND ip = ?"
                + " AND accessed_at BETWEEN now() - interval '1 minute' AND now() + interval '1 minute'", Integer.class,
                admin, IP)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT accessed_at) FROM admin_access_logs", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT string_agg(l::text, '') FROM admin_access_logs l", String.class))
                .doesNotContain("유일한이름");
    }

    @Test
    void 계정을_정지하고_풀고_지우면_그_회원이_남고_거절돼도_남는다() throws Exception {
        String users = "/api/admin/users/" + member;
        as(admin, delete(users)).andExpect(status().isConflict());
        as(admin, post(users + "/block").content("{\"reason\":\"지어낸 까닭\"}")).andExpect(status().isNoContent());
        as(admin, post(users + "/unblock")).andExpect(status().isNoContent());
        as(admin, delete("/api/admin/users/글자")).andExpect(status().isBadRequest());

        assertThat(rows()).containsExactly("DELETE /api/admin/users/{userId} " + member,
                "POST /api/admin/users/{userId}/block " + member, "POST /api/admin/users/{userId}/unblock " + member,
                "DELETE /api/admin/users/{userId} null");
    }

    @Test
    void 신고를_보고_처리하면_리뷰를_쓴_사람만_남고_신고한_사람은_남지_않는다() throws Exception {
        int reporter = TestUsers.member(jdbc);
        int place = TestPlaces.place(jdbc, "보임");
        int review = jdbc.queryForObject("INSERT INTO reviews (user_id, place_id, visited_on, rating, content, no_work)"
                + " VALUES (?, ?, '2026-05-01', 5, '지어낸 글', true) RETURNING id", Integer.class, member, place);
        int report = jdbc.queryForObject("INSERT INTO reports (user_id, review_id, reason)"
                + " VALUES (?, ?, 'AD') RETURNING id", Integer.class, reporter, review);

        as(admin, get("/api/admin/reports")).andExpect(status().isOk());
        as(admin, post("/api/admin/reports/" + report + "/resolve").content("{\"accept\":false}"))
                .andExpect(status().isNoContent());

        assertThat(rows()).containsExactly("GET /api/admin/reports null", "GET /api/admin/reports " + member,
                "POST /api/admin/reports/{id}/resolve null", "POST /api/admin/reports/{id}/resolve " + member);
    }

    @Test
    void 바뀐_기록을_보면_고친_사람이_남는다() throws Exception {
        int place = TestPlaces.place(jdbc, "보임");
        int other = TestUsers.admin(jdbc);
        as(other, patch("/api/admin/places/" + place).content("{\"name\":\"새 이름\"}")).andExpect(status().isOk());

        as(admin, get("/api/admin/changes").param("placeId", String.valueOf(place))).andExpect(status().isOk());

        assertThat(rows()).containsExactly("PATCH /api/admin/places/{id} null", "GET /api/admin/changes null",
                "GET /api/admin/changes " + other);
    }

    @Test
    void 관리자가_아니어서_막힌_요청과_관리자가_아닌_사람의_로그아웃은_남지_않는다() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        as(member, get("/api/admin/users")).andExpect(status().isForbidden());
        as(member, post("/api/logout")).andExpect(status().isNoContent());
        as(admin, get("/api/works")).andExpect(status().isOk());

        assertThat(rows()).isEmpty();
    }

    @Test
    void 관리자가_로그아웃하면_남는다() throws Exception {
        as(admin, post("/api/logout")).andExpect(status().isNoContent());

        assertThat(rows()).containsExactly("로그아웃 null");
        assertThat(jdbc.queryForObject("SELECT admin_id FROM admin_access_logs", Integer.class)).isEqualTo(admin);
    }

    @Test
    void 남기지_못하면_정보도_나가지_않는다() throws Exception {
        jdbc.execute("ALTER TABLE admin_access_logs RENAME TO broken");

        as(admin, get("/api/admin/users").param("q", String.valueOf(member))).andExpect(status().isInternalServerError())
                .andExpect(content().string(""));
    }

    @Test
    void 관리자와_회원이_없어져도_번호가_남는다() throws Exception {
        as(admin, post("/api/admin/users/" + member + "/block").content("{\"reason\":\"지어낸 까닭\"}"));
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", admin, member);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_access_logs WHERE admin_id = ? AND member_id = ?",
                Integer.class, admin, member)).isOne();
    }

    @ParameterizedTest
    @ValueSource(strings = {"UPDATE admin_access_logs SET ip = '198.51.100.1'", "DELETE FROM admin_access_logs",
        "TRUNCATE admin_access_logs"})
    void 일_년이_지나기_전에는_고치거나_지울_수_없다(String sql) {
        jdbc.update("INSERT INTO admin_access_logs (admin_id, accessed_at, ip, action)"
                + " VALUES (?, now() - interval '1 year' + interval '1 minute', ?, '로그인')", admin, IP);

        assertThatThrownBy(() -> jdbc.update(sql)).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("지울 수 없다");
    }

    /** 먼저 남은 것부터, 무엇을 했는지와 회원 번호. */
    private List<String> rows() {
        return jdbc.queryForList("SELECT action || ' ' || COALESCE(member_id::text, 'null') FROM admin_access_logs ORDER BY id",
                String.class);
    }

    private ResultActions as(int user, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(TestUsers.login(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .with(r -> {
                    r.setRemoteAddr(IP);
                    return r;
                }));
    }
}
