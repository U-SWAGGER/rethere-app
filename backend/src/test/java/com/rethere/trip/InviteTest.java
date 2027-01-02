package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rethere.SharedDb;
import com.rethere.user.TestUsers;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 고유 코드로 부르기(#224). 이름과 코드는 지어낸 것이다. */
@SpringBootTest
@Import(SharedDb.class)
@AutoConfigureMockMvc
@Transactional
class InviteTest {

    static final String CODE = "ABCD2345";
    static final String NOBODY = "ZZZZ9999";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int owner;
    int guest;
    int trip;

    @BeforeEach
    void 여행_하나와_친구가_아닌_회원() {
        owner = TestUsers.member(jdbc);
        guest = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = '주희', friend_code = 'WXYZ6789' WHERE id = ?", owner);
        jdbc.update("UPDATE users SET nickname = '지은', friend_code = ?, tag = 'K7M2QX' WHERE id = ?", CODE, guest);
        trip = trip();
    }

    @Test
    void 코드로_부르면_알림이_가고_수락하면_일행이_된다() throws Exception {
        long revision = revision();
        invite(owner, " abcd2345 ").andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value("지은"))
                .andExpect(jsonPath("$.tag").value("K7M2QX"))
                .andExpect(jsonPath("$.sent").value(true)).andExpect(jsonPath("$.length()").value(3));
        assertThat(notified()).containsExactly(
                Map.of("user_id", guest, "type", "TRIP_INVITE", "target_id", trip, "actor_id", owner));
        seesNotification();
        // 수락하기 전에는 볼 수 없다
        see(guest).andExpect(status().isNotFound());
        assertThat(revision()).isEqualTo(revision);

        accept(guest).andExpect(status().isOk()).andExpect(jsonPath("$.tripId").value(trip));
        accept(guest).andExpect(status().isOk());
        see(guest).andExpect(status().isOk()).andExpect(jsonPath("$.owner").value(false));
        assertThat(count("trip_members WHERE trip_id = " + trip)).isEqualTo(2);
        assertThat(revision()).isEqualTo(revision + 1);
        assertThat(notified()).hasSize(2);
    }

    @Test
    void 만든_사람만_부른다() throws Exception {
        int member = TestUsers.member(jdbc);
        join(member, "MEMBER", "JOINED", true);
        mvc.perform(post(url()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + CODE + "\"}"))
                .andExpect(status().isUnauthorized());
        for (String code : List.of(CODE, NOBODY)) {
            invite(member, code).andExpect(status().isForbidden());
            invite(TestUsers.member(jdbc), code).andExpect(status().isNotFound());
        }
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        invite(owner, CODE).andExpect(status().isNotFound());
        assertThat(notified()).isEmpty();
        assertThat(count("invite_counts")).isZero();
    }

    @Test
    void 태그와_모양이_틀린_코드와_내_코드로는_부를_수_없고_세지도_않는다() throws Exception {
        for (String wrong : List.of("K7M2QX", "#K7M2QX", "지은 #K7M2QX", "", "ABCD234", "ABCD23456", "ABCD2340", "WXYZ6789")) {
            invite(owner, wrong).andExpect(status().isBadRequest());
        }
        mvc.perform(post(url()).with(TestUsers.login(owner)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        assertThat(count("trip_members WHERE trip_id = " + trip)).isOne();
        assertThat(count("invite_counts")).isZero();
    }

    @Test
    void 이미_불렀거나_일행이면_일행과_알림과_횟수가_늘지_않는다() throws Exception {
        invite(owner, CODE).andExpect(status().isOk());
        invite(owner, CODE).andExpect(status().isOk()).andExpect(jsonPath("$.sent").value(false));
        assertThat(notified()).hasSize(1);
        assertCounts(1, 0);

        accept(guest).andExpect(status().isOk());
        invite(owner, CODE).andExpect(status().isConflict());
        assertThat(count("trip_members WHERE trip_id = " + trip)).isEqualTo(2);
        assertThat(notified()).hasSize(2);
        assertCounts(1, 0);
    }

    @Test
    void 하루에_열_번까지_보내고_날이_바뀌면_다시_보낸다() throws Exception {
        for (int i = 2; i < 12; i++) {
            String code = "ABCDEF" + (char) ('A' + i) + "2";
            // I와 O는 코드에 쓰지 않는다
            code = code.replace('I', 'X').replace('O', 'Y');
            jdbc.update("UPDATE users SET friend_code = ? WHERE id = ?", code, TestUsers.member(jdbc));
            invite(owner, code).andExpect(status().isOk());
        }
        assertCounts(10, 0);
        invite(owner, CODE).andExpect(status().isTooManyRequests());
        invite(owner, NOBODY).andExpect(status().isTooManyRequests());
        // 여행이 달라도 함께 센다
        trip = trip();
        invite(owner, CODE).andExpect(status().isTooManyRequests());

        jdbc.update("UPDATE invite_counts SET day = day - 1");
        invite(owner, CODE).andExpect(status().isOk());
        assertCounts(1, 0);
    }

    /** 열 번을 틀린 뒤에는 맞는 코드에도 같은 답을 준다. 다르면 계속 맞춰 볼 수 있다. */
    @Test
    void 없는_코드는_따로_세어_하루에_열_번까지다() throws Exception {
        invite(owner, CODE).andExpect(status().isOk());
        for (int i = 0; i < 10; i++) {
            invite(owner, NOBODY).andExpect(status().isNotFound());
        }
        assertCounts(1, 10);
        invite(owner, NOBODY).andExpect(status().isTooManyRequests());
        invite(owner, CODE).andExpect(status().isTooManyRequests());
    }

    @Test
    void 정산에_남은_사람을_다시_불러도_수락하기_전까지_금액이_그대로다() throws Exception {
        int row = join(guest, "MEMBER", "LEFT", true);
        long revision = revision();
        invite(owner, CODE).andExpect(status().isOk()).andExpect(jsonPath("$.sent").value(true));
        invite(owner, CODE).andExpect(jsonPath("$.sent").value(false));
        assertThat(notified()).hasSize(1);
        assertThat(row(row)).containsEntry("status", "LEFT").containsEntry("in_settlement", true);
        assertThat(revision()).isEqualTo(revision);
        see(guest).andExpect(status().isNotFound());
        members().andExpect(jsonPath("$[1].status").value("LEFT")).andExpect(jsonPath("$[1].reinvited").value(true))
                .andExpect(jsonPath("$[1].inSettlement").value(true)).andExpect(jsonPath("$[0].reinvited").doesNotExist());
        seesNotification();
        mvc.perform(get(url() + "/me").with(TestUsers.login(guest))).andExpect(jsonPath("$.expiresAt").isNotEmpty());

        accept(guest).andExpect(status().isOk());
        assertThat(row(row)).containsEntry("status", "JOINED").containsEntry("in_settlement", true)
                .containsEntry("reinvited_until", null);
        // 정산 인원은 바뀌지 않았다
        assertThat(revision()).isEqualTo(revision);
        assertThat(count("trip_members WHERE trip_id = " + trip)).isEqualTo(2);
    }

    @Test
    void 다시_부른_초대도_취소하거나_기간이_지나면_끝난다() throws Exception {
        int row = join(guest, "MEMBER", "LEFT", true);
        invite(owner, CODE);
        mvc.perform(delete("/api/trips/" + trip + "/members/" + row).with(TestUsers.login(owner)).with(csrf()))
                .andExpect(status().isNoContent());
        accept(guest).andExpect(status().isNotFound());
        members().andExpect(jsonPath("$[1].reinvited").doesNotExist());
        assertThat(row(row)).containsEntry("status", "LEFT").containsEntry("in_settlement", true);

        // 같은 시각의 같은 알림은 한 번만 들어간다
        jdbc.update("UPDATE notifications SET send_at = send_at - interval '7 days'");
        invite(owner, CODE).andExpect(jsonPath("$.sent").value(true));
        jdbc.update("UPDATE trip_members SET reinvited_until = now() WHERE id = ?", row);
        accept(guest).andExpect(status().isNotFound());

        jdbc.update("UPDATE notifications SET send_at = send_at - interval '7 days'");
        invite(owner, CODE).andExpect(jsonPath("$.sent").value(true));
        mvc.perform(delete("/api/trips/" + trip + "/members/" + row + "/settlement").with(TestUsers.login(owner)).with(csrf()))
                .andExpect(status().isNoContent());
        accept(guest).andExpect(status().isNotFound());
    }

    @Test
    void 전에_보낸_초대_링크로는_들어올_수_없다() throws Exception {
        String key = jdbc.queryForObject("UPDATE trips SET invite_key = gen_random_uuid(),"
                + " invite_expires_at = now() + interval '7 days' WHERE id = ? RETURNING invite_key::text", String.class, trip);
        mvc.perform(get("/api/invites/" + key).with(TestUsers.login(guest))).andExpect(status().isNotFound());
        mvc.perform(post("/api/invites/" + key + "/accept").with(TestUsers.login(guest)).with(csrf()))
                .andExpect(status().isNotFound());
        assertThat(count("trip_members WHERE trip_id = " + trip)).isOne();
    }

    private String url() {
        return "/api/trips/" + trip + "/invites";
    }

    private ResultActions invite(int user, String code) throws Exception {
        return mvc.perform(post(url()).with(TestUsers.login(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\"}"));
    }

    private ResultActions accept(int user) throws Exception {
        return mvc.perform(post(url() + "/me/accept").with(TestUsers.login(user)).with(csrf()));
    }

    private void seesNotification() throws Exception {
        // 시험은 트랜잭션 하나라서 now()가 알림을 넣은 때보다 앞이다
        jdbc.update("UPDATE notifications SET send_at = now()");
        mvc.perform(get("/api/notifications").with(TestUsers.login(guest)))
                .andExpect(jsonPath("$[0].title").value("지어낸 여행"));
    }

    private ResultActions see(int user) throws Exception {
        return mvc.perform(get("/api/trips/" + trip).with(TestUsers.login(user)));
    }

    private ResultActions members() throws Exception {
        return mvc.perform(get("/api/trips/" + trip + "/members").with(TestUsers.login(owner))).andExpect(status().isOk());
    }

    private void assertCounts(int sent, int missed) {
        assertThat(jdbc.queryForMap("SELECT sent, missed FROM invite_counts WHERE user_id = ?", owner))
                .isEqualTo(Map.of("sent", sent, "missed", missed));
    }

    private Map<String, Object> row(int id) {
        return jdbc.queryForMap("SELECT status, in_settlement, reinvited_until FROM trip_members WHERE id = ?", id);
    }

    private List<Map<String, Object>> notified() {
        return jdbc.queryForList("SELECT user_id, type, target_id, actor_id FROM notifications ORDER BY id");
    }

    private long revision() {
        return jdbc.queryForObject("SELECT settlement_revision FROM trips WHERE id = ?", Long.class, trip);
    }

    private int count(String from) {
        return jdbc.queryForObject("SELECT count(*) FROM " + from, Integer.class);
    }

    private int trip() {
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-30', 2)"
                + " RETURNING id", Integer.class);
        join(owner, "OWNER", "JOINED", true);
        return trip;
    }

    private int join(int user, String role, String status, boolean inSettlement) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, in_settlement, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, ?, CASE WHEN ? = 'JOINED' THEN now() END, gen_random_uuid()) RETURNING id",
                Integer.class, trip, user, role, status, inSettlement, status);
    }
}
