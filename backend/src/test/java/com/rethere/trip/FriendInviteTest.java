package com.rethere.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rethere.user.TestUsers;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 친구를 골라 부르기. 이름은 지어낸 것이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class FriendInviteTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    int owner;
    int friend;
    int trip;
    int friendship;

    @BeforeEach
    void 여행_하나와_친구_하나() {
        owner = TestUsers.member(jdbc);
        friend = TestUsers.member(jdbc);
        jdbc.update("UPDATE users SET nickname = '주희' WHERE id = ?", owner);
        jdbc.update("UPDATE users SET nickname = '지은' WHERE id = ?", friend);
        trip = jdbc.queryForObject("INSERT INTO trips (title, start_date, days) VALUES ('지어낸 여행', '2027-01-30', 2)"
                + " RETURNING id", Integer.class);
        join(owner, "OWNER", "JOINED", true);
        // 친구가 먼저 요청했어도 된다
        friendship = friends(friend, owner, true);
    }

    @Test
    void 부른_친구만_수락해서_일행이_된다() throws Exception {
        long revision = revision();
        invite(owner, friendship).andExpect(status().isNoContent());
        assertThat(state()).isEqualTo("INVITED");
        assertThat(revision()).isEqualTo(revision);
        // 수락하기 전에는 일정을 볼 수 없다
        see(friend).andExpect(status().isNotFound());

        int other = TestUsers.member(jdbc);
        for (int wrong : List.of(other, TestUsers.member(jdbc))) {
            mine(wrong).andExpect(status().isNotFound());
            accept(wrong).andExpect(status().isNotFound());
        }
        mvc.perform(get(url() + "/me")).andExpect(status().isUnauthorized());

        accept(friend).andExpect(status().isOk()).andExpect(jsonPath("$.tripId").value(trip));
        accept(friend).andExpect(status().isOk());
        see(friend).andExpect(status().isOk()).andExpect(jsonPath("$.owner").value(false));
        // 정산 인원이 한 번 늘었다
        assertThat(revision()).isEqualTo(revision + 1);
        assertThat(count("trip_members WHERE trip_id = " + trip)).isEqualTo(2);
        assertThat(notified()).containsExactly(
                Map.of("user_id", friend, "type", "TRIP_INVITE", "target_id", trip, "actor_id", owner),
                Map.of("user_id", owner, "type", "TRIP_JOINED", "target_id", trip, "actor_id", friend));
    }

    /** 새 칸이 생기면 여기서 걸린다. 넣어도 되는지 먼저 정하고 고친다. */
    @Test
    void 수락하기_전에는_제목과_초대한_사람만_보인다() throws Exception {
        invite(owner, friendship);
        Map<String, Object> all = JsonPath.read(mine(friend).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(), "$");
        assertThat(all).containsOnlyKeys("title", "inviterName", "expiresAt")
                .containsEntry("title", "지어낸 여행").containsEntry("inviterName", "주희");
        assertThat(all.get("expiresAt")).isNotNull();
        accept(friend);
        mine(friend).andExpect(status().isOk()).andExpect(jsonPath("$.expiresAt").isEmpty());
    }

    @Test
    void 만든_사람만_부르고_내_친구만_부를_수_있다() throws Exception {
        int member = TestUsers.member(jdbc);
        join(member, "MEMBER", "JOINED", true);
        int memberFriendship = friends(member, friend, true);
        int stranger = TestUsers.member(jdbc);
        int asked = friends(owner, stranger, false);

        mvc.perform(post(url() + "/friends/" + friendship).with(csrf())).andExpect(status().isUnauthorized());
        invite(member, memberFriendship).andExpect(status().isForbidden());
        list(member).andExpect(status().isForbidden());
        invite(friend, friendship).andExpect(status().isNotFound());
        list(friend).andExpect(status().isNotFound());
        // 남의 친구, 수락하지 않은 요청, 없는 번호
        for (int wrong : List.of(memberFriendship, asked, 1)) {
            invite(owner, wrong).andExpect(status().isNotFound());
        }
        assertThat(count("trip_members WHERE status = 'INVITED'")).isZero();
        assertThat(notified()).isEmpty();
    }

    @Test
    void 목록에는_참여하지_않은_내_친구만_있다() throws Exception {
        int joined = TestUsers.member(jdbc);
        friends(owner, joined, true);
        join(joined, "MEMBER", "JOINED", true);
        friends(TestUsers.member(jdbc), owner, false);

        list(owner).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(friendship)).andExpect(jsonPath("$[0].nickname").value("지은"))
                .andExpect(jsonPath("$[0].state").value("NONE")).andExpect(jsonPath("$[0].length()").value(3));
        invite(owner, friendship);
        list(owner).andExpect(jsonPath("$[0].state").value("INVITED"));
        accept(friend);
        list(owner).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void 다시_불러도_한_번만_알리고_취소하면_수락할_수_없다() throws Exception {
        invite(owner, friendship).andExpect(status().isNoContent());
        invite(owner, friendship).andExpect(status().isNoContent());
        assertThat(notified()).hasSize(1);

        cancel();
        mine(friend).andExpect(status().isNotFound());
        accept(friend).andExpect(status().isNotFound());
        list(owner).andExpect(jsonPath("$[0].state").value("NONE"));

        invite(owner, friendship).andExpect(status().isNoContent());
        accept(friend).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT in_settlement FROM trip_members WHERE user_id = ?", Boolean.class, friend)).isTrue();
    }

    @Test
    void 일곱_날이_지나면_끝나고_다시_부르면_다시_알린다() throws Exception {
        invite(owner, friendship);
        String row = " FROM trip_members WHERE trip_id = " + trip + " AND user_id = " + friend;
        assertThat(jdbc.queryForObject("SELECT invited_until = now() + interval '7 days'" + row, Boolean.class)).isTrue();

        jdbc.update("UPDATE trip_members SET invited_until = now() WHERE trip_id = ? AND user_id = ?", trip, friend);
        // 같은 시각의 같은 알림은 한 번만 들어간다. 이레 전에 보낸 것으로 바꾼다
        jdbc.update("UPDATE notifications SET send_at = send_at - interval '7 days'");
        mine(friend).andExpect(status().isNotFound());
        accept(friend).andExpect(status().isNotFound());
        list(owner).andExpect(jsonPath("$[0].state").value("NONE"));

        invite(owner, friendship).andExpect(status().isNoContent());
        assertThat(notified()).hasSize(2);
        assertThat(jdbc.queryForObject("SELECT invited_until = now() + interval '7 days'" + row, Boolean.class)).isTrue();
        accept(friend).andExpect(status().isOk());
    }

    @Test
    void 링크가_끝나도_친구_초대는_남는다() throws Exception {
        invite(owner, friendship);
        jdbc.update("UPDATE trips SET invite_key = gen_random_uuid(), invite_expires_at = now() WHERE id = ?", trip);
        accept(friend).andExpect(status().isOk());
    }

    @Test
    void 이미_일행이거나_정산에_남은_사람은_부르지_않는다() throws Exception {
        int row = join(friend, "MEMBER", "LEFT", true);
        long revision = revision();
        list(owner).andExpect(jsonPath("$[0].state").value("LEFT"));
        invite(owner, friendship).andExpect(status().isConflict());
        assertThat(state()).isEqualTo("LEFT");
        mine(friend).andExpect(status().isNotFound());

        jdbc.update("UPDATE trip_members SET status = 'JOINED', joined_at = now() WHERE id = ?", row);
        invite(owner, friendship).andExpect(status().isConflict());
        assertThat(state()).isEqualTo("JOINED");
        assertThat(revision()).isEqualTo(revision);
        assertThat(notified()).isEmpty();
    }

    @Test
    void 지운_여행의_초대는_열리지_않는다() throws Exception {
        invite(owner, friendship);
        jdbc.update("UPDATE trips SET deleted_at = now() WHERE id = ?", trip);
        mine(friend).andExpect(status().isNotFound());
        accept(friend).andExpect(status().isNotFound());
        invite(owner, friendship).andExpect(status().isNotFound());
        list(owner).andExpect(status().isNotFound());
    }

    private String url() {
        return "/api/trips/" + trip + "/invites";
    }

    private ResultActions list(int user) throws Exception {
        return mvc.perform(get(url() + "/friends").with(TestUsers.login(user)));
    }

    private ResultActions invite(int user, int id) throws Exception {
        return mvc.perform(post(url() + "/friends/" + id).with(TestUsers.login(user)).with(csrf()));
    }

    private ResultActions mine(int user) throws Exception {
        return mvc.perform(get(url() + "/me").with(TestUsers.login(user)));
    }

    private ResultActions accept(int user) throws Exception {
        return mvc.perform(post(url() + "/me/accept").with(TestUsers.login(user)).with(csrf()));
    }

    private void cancel() throws Exception {
        int row = jdbc.queryForObject("SELECT id FROM trip_members WHERE trip_id = ? AND user_id = ?", Integer.class, trip, friend);
        mvc.perform(delete("/api/trips/" + trip + "/members/" + row).with(TestUsers.login(owner)).with(csrf()))
                .andExpect(status().isNoContent());
    }

    private ResultActions see(int user) throws Exception {
        return mvc.perform(get("/api/trips/" + trip).with(TestUsers.login(user)));
    }

    private String state() {
        return jdbc.queryForObject("SELECT status FROM trip_members WHERE trip_id = ? AND user_id = ?", String.class, trip, friend);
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

    private int friends(int requester, int receiver, boolean accepted) {
        return jdbc.queryForObject("INSERT INTO friendships (requester_id, receiver_id, requested_at, accepted_at)"
                + " VALUES (?, ?, now(), CASE WHEN ? THEN now() END) RETURNING id", Integer.class, requester, receiver, accepted);
    }

    private int join(int user, String role, String status, boolean inSettlement) {
        return jdbc.queryForObject("INSERT INTO trip_members (trip_id, user_id, role, status, in_settlement, joined_at, record_key)"
                + " VALUES (?, ?, ?, ?, ?, CASE WHEN ? = 'JOINED' THEN now() END, gen_random_uuid()) RETURNING id",
                Integer.class, trip, user, role, status, inSettlement, status);
    }
}
