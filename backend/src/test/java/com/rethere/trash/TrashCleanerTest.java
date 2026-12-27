package com.rethere.trash;

import static org.assertj.core.api.Assertions.assertThat;

import com.rethere.user.TestUsers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
@Transactional
class TrashCleanerTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    TrashCleaner cleaner;

    @Autowired
    ScheduledTaskHolder scheduled;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 지운_지_30일이_지난_여행만_일행과_함께_없앤다() {
        int kept = trip("NULL");
        int recent = trip("now() - interval '29 days 23 hours'");
        int old = trip("now() - interval '30 days'");

        cleaner.clean();

        assertThat(jdbc.queryForList("SELECT id FROM trips", Integer.class))
                .containsExactlyInAnyOrder(kept, recent).doesNotContain(old);
        assertThat(jdbc.queryForList("SELECT trip_id FROM trip_members", Integer.class))
                .containsExactlyInAnyOrder(kept, recent);
    }

    @Test
    void 지출과_메모가_있는_여행도_모두_함께_없앤다() {
        int old = trip("now() - interval '30 days'");
        int member = jdbc.queryForObject("SELECT id FROM trip_members WHERE trip_id = ?", Integer.class, old);
        jdbc.update("INSERT INTO expenses (trip_id, name, amount, payer_id, created_by) VALUES (?, '지어낸 지출', 1000, ?, ?)",
                old, member, member);
        jdbc.update("INSERT INTO trip_memos (trip_id, content, created_by, updated_by) VALUES (?, '지어낸 메모', ?, ?)",
                old, member, member);

        cleaner.clean();

        assertThat(jdbc.queryForObject("SELECT (SELECT count(*) FROM trips) + (SELECT count(*) FROM trip_members)"
                + " + (SELECT count(*) FROM expenses) + (SELECT count(*) FROM trip_memos)", Integer.class)).isZero();
    }

    @Test
    void 서버가_켜져_있으면_저절로_돈다() {
        assertThat(scheduled.getScheduledTasks()).anyMatch(task -> task.toString().contains("TrashCleaner.clean"));
    }

    private int trip(String deletedAt) {
        int id = jdbc.queryForObject("INSERT INTO trips (title, start_date, days, deleted_at)"
                + " VALUES ('지어낸 여행', '2027-01-14', 1, " + deletedAt + ") RETURNING id", Integer.class);
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, role, status, joined_at, record_key)"
                + " VALUES (?, ?, 'OWNER', 'JOINED', now(), gen_random_uuid())", id, TestUsers.member(jdbc));
        return id;
    }
}
