package com.rethere.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.SharedDb;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class SignupTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 이름과_세_가지_동의를_받으면_가입된다() throws Exception {
        int id = TestUsers.notJoined(jdbc);
        jdbc.update("INSERT INTO user_logins (provider, provider_user_id, user_id) VALUES ('NAVER', '지어낸 번호', ?)", id);

        signup(id, "  가나다라마바사아자차카타  ", true, true, true).andExpect(status().isNoContent());

        mvc.perform(get("/api/me").with(TestUsers.login(id)))
                .andExpect(jsonPath("$.nickname").value("가나다라마바사아자차카타"))
                .andExpect(jsonPath("$.joined").value(true))
                .andExpect(jsonPath("$.providers[0]").value("NAVER"));
        assertThat(jdbc.queryForObject("SELECT friend_code FROM users WHERE id = ?", String.class, id))
                .matches("[A-HJ-NP-Z2-9]{8}");
        assertThat(jdbc.queryForList("SELECT item FROM user_consents WHERE user_id = ? AND agreed_at IS NOT NULL",
                String.class, id)).containsExactlyInAnyOrder("AGE_14", "TERMS", "PRIVACY");
    }

    // 빈 이름, 공백, 전각 공백과 nbsp, 폭이 없는 글자, 제어 문자, 13자
    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\u3000\u00a0", "\u200b\u200b", "가\\u0000나", "가\\n나", "가나다라마바사아자차카타파"})
    void 쓸_수_없는_이름은_400이다(String nickname) throws Exception {
        int id = TestUsers.notJoined(jdbc);
        signup(id, nickname, true, true, true).andExpect(status().isBadRequest());
        assertNotJoined(id);

        int member = TestUsers.member(jdbc);
        rename(member, nickname).andExpect(status().isBadRequest());
        assertThat(nickname(member)).isEqualTo("지어낸 회원");
    }

    @Test
    void 하나라도_동의하지_않으면_400이다() throws Exception {
        int id = TestUsers.notJoined(jdbc);
        signup(id, "지어낸 이름", false, true, true).andExpect(status().isBadRequest());
        signup(id, "지어낸 이름", true, false, true).andExpect(status().isBadRequest());
        signup(id, "지어낸 이름", true, true, false).andExpect(status().isBadRequest());
        send(id, "{\"nickname\":\"지어낸 이름\"}").andExpect(status().is4xxClientError());
        assertNotJoined(id);
    }

    @Test
    void 이미_가입했으면_409이고_이름이_바뀌지_않는다() throws Exception {
        int id = TestUsers.member(jdbc);
        signup(id, "다른 이름", true, true, true).andExpect(status().isConflict());
        assertThat(nickname(id)).isEqualTo("지어낸 회원");
    }

    @Test
    void 로그인하지_않으면_가입할_수_없다() throws Exception {
        mvc.perform(post("/api/signup").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 이름을_고치면_내_이름만_바뀐다() throws Exception {
        int me = TestUsers.member(jdbc);
        int other = TestUsers.member(jdbc);

        rename(me, " 새 이름 ").andExpect(status().isNoContent());

        mvc.perform(get("/api/me").with(TestUsers.login(me))).andExpect(jsonPath("$.nickname").value("새 이름"));
        assertThat(nickname(other)).isEqualTo("지어낸 회원");
    }

    @Test
    void 닉네임이_같아도_가입되고_태그로_구분된다() throws Exception {
        int first = TestUsers.notJoined(jdbc);
        int second = TestUsers.notJoined(jdbc);

        signup(first, "민지", true, true, true).andExpect(status().isNoContent());
        signup(second, "민지", true, true, true).andExpect(status().isNoContent());

        assertThat(tag(first)).matches("[A-HJ-NP-Z2-9]{6}").isNotEqualTo(tag(second));
        assertThat(tag(second)).matches("[A-HJ-NP-Z2-9]{6}");
    }

    @Test
    void 닉네임을_바꿔도_태그는_그대로다() throws Exception {
        int me = TestUsers.member(jdbc);
        String before = tag(me);

        rename(me, "새 이름").andExpect(status().isNoContent());

        assertThat(tag(me)).isEqualTo(before);
    }

    @Test
    void 다른_회원과_같은_태그는_DB가_막는다() {
        int me = TestUsers.member(jdbc);
        String taken = tag(TestUsers.member(jdbc));

        assertThatThrownBy(() -> jdbc.update("UPDATE users SET tag = ? WHERE id = ?", taken, me))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void 가입을_끝내지_않으면_이름을_고칠_수_없다() throws Exception {
        rename(TestUsers.notJoined(jdbc), "새 이름").andExpect(status().isForbidden());
    }

    @Test
    void 지도에_동의하면_내_계정에만_남고_다시_동의해도_처음_때가_남는다() throws Exception {
        int me = TestUsers.member(jdbc);
        int other = TestUsers.member(jdbc);
        assertMapConsent(me, false);

        agreeToMap(me).andExpect(status().isNoContent());
        jdbc.update("UPDATE user_consents SET agreed_at = TIMESTAMPTZ '2026-01-02 00:00Z' WHERE user_id = ?", me);
        agreeToMap(me).andExpect(status().isNoContent());

        assertMapConsent(me, true);
        assertMapConsent(other, false);
        assertThat(jdbc.queryForList("SELECT item FROM user_consents WHERE user_id = ?"
                + " AND agreed_at = TIMESTAMPTZ '2026-01-02 00:00Z'", String.class, me)).containsExactly("NAVER_MAP");
    }

    @Test
    void 지도_동의를_취소하면_내_것만_지우고_가입할_때의_동의는_남는다() throws Exception {
        int me = TestUsers.notJoined(jdbc);
        signup(me, "지어낸 이름", true, true, true).andExpect(status().isNoContent());
        int other = TestUsers.member(jdbc);
        agreeToMap(me).andExpect(status().isNoContent());
        agreeToMap(other).andExpect(status().isNoContent());

        cancelMap(me).andExpect(status().isNoContent());
        // 이미 취소했어도 같다
        cancelMap(me).andExpect(status().isNoContent());

        assertMapConsent(me, false);
        assertMapConsent(other, true);
        assertThat(jdbc.queryForList("SELECT item FROM user_consents WHERE user_id = ?", String.class, me))
                .containsExactlyInAnyOrder("AGE_14", "TERMS", "PRIVACY");
    }

    @Test
    void 가입한_사람만_지도_동의를_계정에_남긴다() throws Exception {
        mvc.perform(put("/api/me/map-consent").with(csrf())).andExpect(status().isUnauthorized());
        int id = TestUsers.notJoined(jdbc);
        agreeToMap(id).andExpect(status().isForbidden());
        mvc.perform(delete("/api/me/map-consent").with(csrf())).andExpect(status().isUnauthorized());
        cancelMap(id).andExpect(status().isForbidden());
        assertMapConsent(id, false);
    }

    @Test
    void 분석에_동의한_사람의_채널만_그_주의_합계에_더한다() throws Exception {
        int agreed = TestUsers.notJoined(jdbc);
        joinFrom(agreed, ",\"usage\":true,\"channel\":\"THREADS\"");
        joinFrom(TestUsers.notJoined(jdbc), ",\"usage\":true,\"channel\":\"THREADS\"");
        // 동의하지 않았으면 채널을 보내도 쓰지 않는다
        int refused = TestUsers.notJoined(jdbc);
        joinFrom(refused, ",\"usage\":false,\"channel\":\"THREADS\"");
        joinFrom(TestUsers.notJoined(jdbc), ",\"channel\":\"INSTA\"");
        // 꼬리표가 없거나 정하지 않은 이름이어도 가입은 된다
        joinFrom(TestUsers.notJoined(jdbc), ",\"usage\":true");
        joinFrom(TestUsers.notJoined(jdbc), ",\"usage\":true,\"channel\":\"지어낸 채널\"");

        assertThat(signups()).containsExactly("THREADS 2", "UNKNOWN 4");
        mvc.perform(get("/api/me").with(TestUsers.login(agreed))).andExpect(jsonPath("$.usageConsent").value(true));
        mvc.perform(get("/api/me").with(TestUsers.login(refused))).andExpect(jsonPath("$.usageConsent").value(false));
    }

    @Test
    void 가입하지_못하면_채널별_가입_수에_더하지_않는다() throws Exception {
        signup(TestUsers.notJoined(jdbc), "지어낸 이름", true, true, false).andExpect(status().isBadRequest());
        signup(TestUsers.member(jdbc), "지어낸 이름", true, true, true).andExpect(status().isConflict());
        assertThat(signups()).isEmpty();
    }

    private void joinFrom(int id, String more) throws Exception {
        send(id, "{\"nickname\":\"지어낸 이름\",\"ageOver14\":true,\"terms\":true,\"privacy\":true%s}".formatted(more))
                .andExpect(status().isNoContent());
    }

    private List<String> signups() {
        return jdbc.queryForList("SELECT channel || ' ' || signups FROM signup_counts"
                + " WHERE week = date_trunc('week', now() AT TIME ZONE 'Asia/Seoul')::date ORDER BY 1", String.class);
    }

    private ResultActions agreeToMap(int id) throws Exception {
        return mvc.perform(put("/api/me/map-consent").with(TestUsers.login(id)).with(csrf()));
    }

    private ResultActions cancelMap(int id) throws Exception {
        return mvc.perform(delete("/api/me/map-consent").with(TestUsers.login(id)).with(csrf()));
    }

    private void assertMapConsent(int id, boolean expected) throws Exception {
        mvc.perform(get("/api/me").with(TestUsers.login(id))).andExpect(jsonPath("$.mapConsent").value(expected));
    }

    private ResultActions rename(int id, String nickname) throws Exception {
        return mvc.perform(patch("/api/me").with(TestUsers.login(id)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"%s\"}".formatted(nickname)));
    }

    private String nickname(int id) {
        return jdbc.queryForObject("SELECT nickname FROM users WHERE id = ?", String.class, id);
    }

    private String tag(int id) {
        return jdbc.queryForObject("SELECT tag FROM users WHERE id = ?", String.class, id);
    }

    private ResultActions signup(int id, String nickname, boolean age, boolean terms, boolean privacy) throws Exception {
        return send(id, "{\"nickname\":\"%s\",\"ageOver14\":%b,\"terms\":%b,\"privacy\":%b}"
                .formatted(nickname, age, terms, privacy));
    }

    private ResultActions send(int id, String json) throws Exception {
        return mvc.perform(post("/api/signup").with(TestUsers.login(id)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void assertNotJoined(int id) {
        assertThat(jdbc.queryForObject("SELECT joined_at IS NULL AND friend_code IS NULL AND tag IS NULL FROM users WHERE id = ?",
                Boolean.class, id)).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_consents WHERE user_id = ?", Integer.class, id)).isZero();
    }
}
