package com.rethere;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 빈 PostgreSQL에 Flyway를 적용하고 서버를 켠다. 장소는 지어낸 값이다. */
@SpringBootTest
@Testcontainers
class SchemaMigrationTest {

    // infra/compose.yaml과 같은 버전
    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    JdbcTemplate jdbc;

    @Test
    // 표를 더해도 깨지지 않게, 초기 표가 있는지만 본다
    void 빈_DB에_초기_표_7개가_있다() {
        assertThat(jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class))
                .contains("works", "places", "place_aliases", "appearances", "scenes", "sources", "place_status");
    }

    @Test
    void 위치를_숨기는_장소에는_좌표를_넣을_수_없다() {
        insertPlace("EXACT", 1.0);
        insertPlace("AREA_ONLY", null);
        insertPlace("HIDDEN", null);

        assertThatThrownBy(() -> insertPlace("AREA_ONLY", 1.0)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertPlace("HIDDEN", 1.0)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertPlace("없는 값", null)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 위치_공개_정도를_빠뜨리면_넣을_수_없다() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO places (name, visibility, needs_new_address, needs_coordinates)
                VALUES ('지어낸 장소', '보임', false, false)
                """)).isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("location_visibility");
    }

    private void insertPlace(String locationVisibility, Double coordinate) {
        jdbc.update("""
                INSERT INTO places (name, latitude, longitude, visibility, needs_new_address, needs_coordinates,
                                    location_visibility)
                VALUES ('지어낸 장소', ?, ?, '보임', false, false, ?)
                """, coordinate, coordinate, locationVisibility);
    }
}
