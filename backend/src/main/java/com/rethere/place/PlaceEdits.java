package com.rethere.place;

import com.rethere.user.CurrentUser;
import java.util.Objects;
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

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    PlaceEdits(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /** 두 관리자가 함께 고쳐도 이전 값이 맞게 적히도록 잠근다. 값은 다음 문장에서 읽는다. 없는 장소면 404다. */
    public void lock(int placeId) {
        jdbc.sql("SELECT id FROM places WHERE id = ? FOR UPDATE").param(placeId).query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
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
