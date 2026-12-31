package com.rethere.user;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** 시험에서 쓰는 지어낸 사용자. {@code mvc.perform(get("/api/me").with(TestUsers.login(id)))} */
public final class TestUsers {

    private static final String CODE = "upper(left(md5(random()::text), 8))";
    // 태그에는 0과 1을 쓸 수 없다
    private static final String TAG = "translate(upper(left(md5(random()::text), 6)), '01', 'GH')";

    private TestUsers() {
    }

    public static int notJoined(JdbcTemplate jdbc) {
        return insert(jdbc, "(NULL, 'USER', NULL, NULL, NULL)");
    }

    public static int member(JdbcTemplate jdbc) {
        return insert(jdbc, "('지어낸 회원', 'USER', now(), " + CODE + ", " + TAG + ")");
    }

    public static int admin(JdbcTemplate jdbc) {
        return insert(jdbc, "('지어낸 관리자', 'ADMIN', now(), " + CODE + ", " + TAG + ")");
    }

    public static RequestPostProcessor login(int userId) {
        return user(String.valueOf(userId));
    }

    private static int insert(JdbcTemplate jdbc, String values) {
        return jdbc.queryForObject("INSERT INTO users (nickname, role, joined_at, friend_code, tag) VALUES " + values
                + " RETURNING id", Integer.class);
    }
}
