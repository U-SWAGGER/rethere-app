package com.rethere;

import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;

/** 시험에서 쓰는 지어낸 작품과 장소. 번호는 DB가 정한 것을 돌려받아 쓴다. 초기 데이터가 들어와도 부딪히지 않는다. */
public final class TestPlaces {

    private TestPlaces() {
    }

    /** 공개일을 모르면 null을 넣는다. */
    public static int work(JdbcTemplate jdbc, String title, LocalDate releasedOn) {
        return id(jdbc, "INSERT INTO works (title, type, released_on) VALUES (?, '드라마', ?) RETURNING id",
                title, releasedOn);
    }

    /** visibility는 보임, 숨김, 없어진 촬영지 가운데 하나다. 위치는 공개(EXACT)이고 좌표는 없다. */
    public static int place(JdbcTemplate jdbc, String visibility) {
        return id(jdbc, "INSERT INTO places (name, visibility, needs_new_address, needs_coordinates, location_visibility)"
                + " VALUES ('지어낸 장소', ?, false, false, 'EXACT') RETURNING id", visibility);
    }

    /** 작품을 장소에서 찍었다는 사실. visibility는 보임이나 숨김이다. */
    public static int appearance(JdbcTemplate jdbc, int workId, int placeId, String visibility) {
        return id(jdbc, "INSERT INTO appearances (work_id, place_id, in_2022_data, check_icon, visibility)"
                + " VALUES (?, ?, false, '없음', ?) RETURNING id", workId, placeId, visibility);
    }

    private static int id(JdbcTemplate jdbc, String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }
}
