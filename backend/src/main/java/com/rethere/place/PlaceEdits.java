package com.rethere.place;

import com.rethere.user.CurrentUser;
import java.util.Objects;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 관리자가 장소의 값을 고치고 change_logs에 남기는 일. 고치기와 되돌리기가 함께 쓴다. 부르는 쪽의 트랜잭션 안에서만 쓴다.
 * table, column, where에는 코드에 적은 이름만 넣는다. 사용자가 보낸 글자를 넣으면 안 된다.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class PlaceEdits {

    /** 위치를 숨길 때 이력에 값 대신 적는다 (docs/15 3장). */
    static final String MASKED = "가림";

    /** 관리자가 고르는 일곱 가지 상태를 구하는 SQL. places는 p, place_status는 s로 부르고, s는 LEFT JOIN한다. */
    static final String STATE = """
            CASE WHEN p.visibility = '없어진 촬영지' OR s.existence = '없어짐' THEN '없어진 촬영지'
                 ELSE COALESCE(s.access, '모름') END""";

    /** 공식 자료가 있는가를 구하는 SQL. places는 p로 부른다. 숨긴 촬영 사실의 출처는 세지 않는다. */
    static final String HAS_OFFICIAL = """
            EXISTS (SELECT 1 FROM appearances a JOIN sources o ON o.appearance_id = a.id
                    WHERE a.place_id = p.id AND a.visibility <> '숨김' AND o.is_official)""";

    private static final String GONE = "없어진 촬영지";
    private static final Set<String> ACCESS = Set.of("자유", "유료·예약", "사유지", "통제", "불가", "모름");

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    private record Now(String state, boolean hidden) {
    }

    PlaceEdits(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /** 두 관리자가 함께 고쳐도 이전 값이 맞게 적히도록 잠근다. 값은 다음 문장에서 읽는다. 없는 장소면 404다. */
    public void lock(int placeId) {
        jdbc.sql("SELECT id FROM places WHERE id = ? FOR UPDATE").param(placeId).query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** 확인 아이콘을 이것으로 바꿔도 되는가. 공식 자료가 있으면 공식만, 없으면 비공식만 붙일 수 있다. 미분류로는 늘 바꿀 수 있다. */
    static boolean allowed(Place.Check check, boolean hasOfficial) {
        return check == Place.Check.UNVERIFIED || (check == Place.Check.OFFICIAL) == hasOfficial;
    }

    /** 값이 다를 때만 고치고 기록한다. table은 places나 place_status다. */
    public void set(String table, String column, int placeId, Object value) {
        String key = table.equals("places") ? "id" : "place_id";
        String old = jdbc.sql("SELECT " + column + "::text FROM " + table + " WHERE " + key + " = ?").param(placeId)
                .query((row, n) -> new String[] {row.getString(1)}).single()[0];
        String text = value == null ? null : value.toString();
        if (Objects.equals(old, text)) {
            return;
        }
        jdbc.sql("UPDATE " + table + " SET " + column + " = ? WHERE " + key + " = ?").params(value, placeId).update();
        jdbc.sql("""
                INSERT INTO change_logs (user_id, table_name, row_id, column_name, old_value, new_value)
                VALUES (?, ?, ?, ?, ?, ?)
                """).params(currentUser.get().getId(), table, placeId, column, old, text).update();
    }

    /** 일곱 가지 상태 가운데 하나로 바꾼다. 지금과 같으면 아무것도 하지 않는다. 없는 상태면 400이다. 촬영 사실은 바뀌지 않는다. */
    public void changeState(int placeId, Object state) {
        boolean gone = GONE.equals(state);
        if (!gone && !(state instanceof String access && ACCESS.contains(access))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "없는 상태다");
        }
        Now now = jdbc.sql("SELECT " + STATE + " AS state, p.visibility = '숨김' AS hidden"
                + " FROM places p LEFT JOIN place_status s ON s.place_id = p.id WHERE p.id = ?").param(placeId)
                .query(Now.class).single();
        if (now.state().equals(state)) {
            return;
        }
        jdbc.sql("""
                INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '모름', '모름', '모름')
                ON CONFLICT DO NOTHING
                """).param(placeId).update();
        // 숨긴 장소는 상태를 고쳐도 숨긴 채로 둔다
        if (!now.hidden()) {
            set("places", "visibility", placeId, gone ? GONE : "보임");
        }
        if (gone) {
            set("place_status", "existence", placeId, "없어짐");
            return;
        }
        if (now.state().equals(GONE)) {
            set("place_status", "existence", placeId, "있음");
        }
        set("place_status", "access", placeId, state);
    }

    /** 위치를 알 수 있는 값을 비운다. 이력에는 값 대신 "가림"으로 적는다. 비어 있던 줄은 기록하지 않는다. */
    public void erase(String table, String column, String where, int placeId) {
        jdbc.sql("""
                WITH erased AS (UPDATE %1$s SET %2$s = NULL WHERE %3$s AND %2$s IS NOT NULL RETURNING id)
                INSERT INTO change_logs (user_id, table_name, row_id, column_name, old_value)
                SELECT :me, '%1$s', id, '%2$s', :masked FROM erased
                """.formatted(table, column, where))
                .param("place", placeId).param("me", currentUser.get().getId()).param("masked", MASKED).update();
    }
}
