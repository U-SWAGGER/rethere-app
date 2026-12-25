package com.rethere;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * V 파일로 들어온 데이터에 내보내면 안 되는 값이 없는지 본다. 규칙은 docs/11, docs/15 3장에 있다.
 * 공개 저장소라서 초기 데이터를 커밋하기 전에 PC에서 먼저 돌린다 (contracts/README.md).
 * 찾은 값은 적지 않고 종류와 번호만 적는다. CI 기록도 공개되기 때문이다.
 */
@SpringBootTest
@Testcontainers
class LocationSafetyTest {

    // 위치 공개는 location_visibility로만 판단한다. 출입이 "불가"인 것과는 다른 값이다.
    // 주소는 번지가 붙었는지만 본다. 이름과 안내에 든 단서는 찾지 못하므로 사람의 승인을 대신하지 않는다
    static final String VIOLATIONS = """
            WITH closed AS (SELECT * FROM places WHERE location_visibility <> 'EXACT'),
                 closed_apps AS (SELECT a.* FROM appearances a JOIN closed c ON c.id = a.place_id)
            SELECT '숨긴 장소 ' || id FROM places WHERE visibility = '숨김'
            UNION ALL SELECT '숨긴 촬영 사실 ' || id FROM appearances WHERE visibility = '숨김'
            UNION ALL SELECT '다듬지 않은 장면 ' || id FROM scenes WHERE text_status <> '다듬음'
            UNION ALL SELECT '비공개 장소의 자세한 주소 ' || id FROM closed
                WHERE location_visibility = 'HIDDEN' AND address IS NOT NULL
                   OR address !~ '(동|가|읍|면|리)$' OR address ~ '(로|길)\\s*[0-9]+(-[0-9]+)?(\\s|,|$)'
            UNION ALL SELECT '비공개 장소의 휴무일이나 이용 시간 ' || id FROM closed
                WHERE num_nonnulls(closed_days, closed_days_source, closed_days_checked, open_info) > 0
            UNION ALL SELECT '비공개 장소의 별칭 ' || place_id FROM place_aliases WHERE place_id IN (SELECT id FROM closed)
            UNION ALL SELECT '비공개 장소의 촬영 안내 ' || id FROM closed_apps WHERE notice IS NOT NULL
            UNION ALL SELECT '비공개 장소의 장면 ' || id FROM scenes WHERE appearance_id IN (SELECT id FROM closed_apps)
            UNION ALL SELECT '비공개 장소의 출처 ' || id FROM sources WHERE appearance_id IN (SELECT id FROM closed_apps)
            """;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void V_파일로_들어온_데이터에_내보내면_안_되는_값이_없다() {
        assertThat(violations()).isEmpty();
    }

    /** 받은 데이터가 없으면 모두 0줄이어야 한다. 기록 없이 데이터만 넣은 것도 여기서 찾는다. 다른 시험이 넣은 값은 되돌아간다. */
    @Test
    void V_파일로_들어온_줄_수가_받은_기록과_같다() {
        Map<String, Long> rows = new HashMap<>();
        for (String table : ContractFilesTest.TABLES) {
            rows.put(table, jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class));
        }
        assertThat(rows).isEqualTo(ContractFilesTest.expectedRows());
    }

    @Test
    @Transactional
    void 공개한_장소와_승인한_값만_있는_비공개_장소는_통과한다() {
        // 잠시 닫은 문화재: 출입은 불가, 위치는 공개
        long open = place("EXACT", "보임", "지어낸시 가짜로 12");
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '있음', '불가', '모름')", open);
        jdbc.update("INSERT INTO place_aliases (place_id, alias) VALUES (?, '지어낸 별칭')", open);
        place("AREA_ONLY", "보임", "지어낸시 가짜동");
        place("AREA_ONLY", "보임", "지어낸시 가짜로3가");
        place("HIDDEN", "보임", null);

        assertThat(violations()).isEmpty();
    }

    @Test
    @Transactional
    void 내보내면_안_되는_값을_종류마다_찾아낸다() {
        long hidden = place("EXACT", "숨김", null);
        long road = place("AREA_ONLY", "보임", "지어낸시 가짜로 12");
        long building = place("AREA_ONLY", "보임", "지어낸시 가짜길 3-1 지어낸빌라 2동");
        long area = place("HIDDEN", "보임", "지어낸시 가짜동");
        // 출입이 자유로워도 위치 공개 값만 본다
        jdbc.update("INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '있음', '자유', '모름')", road);
        jdbc.update("UPDATE places SET closed_days = '월요일' WHERE id = ?", road);
        jdbc.update("INSERT INTO place_aliases (place_id, alias) VALUES (?, '지어낸 별칭')", road);
        long work = id("INSERT INTO works (title, type) VALUES ('지어낸 작품', '드라마') RETURNING id");
        long app = id("INSERT INTO appearances (work_id, place_id, in_2022_data, check_icon, visibility, notice)"
                + " VALUES (?, ?, false, '없음', '숨김', '지어낸 안내') RETURNING id", work, road);
        long scene = id("INSERT INTO scenes (appearance_id, description) VALUES (?, '지어낸 장면') RETURNING id", app);
        long source = id("INSERT INTO sources (appearance_id, url, source_type, is_official)"
                + " VALUES (?, 'https://example.com', '기사', false) RETURNING id", app);

        assertThat(violations()).containsExactlyInAnyOrder(
                "숨긴 장소 " + hidden, "숨긴 촬영 사실 " + app, "다듬지 않은 장면 " + scene,
                "비공개 장소의 자세한 주소 " + road, "비공개 장소의 자세한 주소 " + building, "비공개 장소의 자세한 주소 " + area,
                "비공개 장소의 휴무일이나 이용 시간 " + road, "비공개 장소의 별칭 " + road,
                "비공개 장소의 촬영 안내 " + app, "비공개 장소의 장면 " + scene, "비공개 장소의 출처 " + source);
    }

    private List<String> violations() {
        return jdbc.queryForList(VIOLATIONS, String.class);
    }

    private long place(String locationVisibility, String visibility, String address) {
        return id("INSERT INTO places (name, address, visibility, needs_new_address, needs_coordinates, location_visibility)"
                + " VALUES ('지어낸 장소', ?, ?, false, false, ?) RETURNING id", address, visibility, locationVisibility);
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
