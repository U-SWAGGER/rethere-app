package com.rethere.place;

import com.rethere.user.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 관리자가 장소 자료를 보고 고친다. 숨긴 장소도 나온다. 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다.
 * 고친 것은 칸마다 change_logs에 남긴다. 마지막 확인일은 리뷰로만 바뀌므로 여기서 고치지 않는다.
 */
@RestController
@RequestMapping("/api/admin/places")
class AdminPlaceController {

    private static final String GONE = "없어진 촬영지";
    private static final Set<String> ACCESS = Set.of("자유", "유료·예약", "사유지", "통제", "불가", "모름");

    private static final String SELECT = """
            SELECT p.id, p.name, p.address,
                   CASE WHEN p.visibility = '없어진 촬영지' OR s.existence = '없어짐' THEN '없어진 촬영지'
                        ELSE COALESCE(s.access, '모름') END AS state,
                   s.last_checked_on, p.location_visibility = 'EXACT' AS location_open, p.visibility = '숨김' AS hidden
            FROM places p LEFT JOIN place_status s ON s.place_id = p.id
            """;

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    AdminPlaceController(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /**
     * @param state 자유, 유료·예약, 사유지, 통제, 불가, 모름, 없어진 촬영지 가운데 하나
     * @param lastCheckedOn null이면 갈 수 있는 곳이어도 화면에는 "확인 중"으로 나온다
     * @param locationOpen 거짓이면 주소를 고칠 수 없다
     */
    record AdminPlace(Integer id, String name, String address, String state, LocalDate lastCheckedOn,
            boolean locationOpen, boolean hidden) {
    }

    /** 이름 순서로 모두 준다. */
    @GetMapping
    List<AdminPlace> list() {
        // ponytail: 쪽을 나누지 않는다. 지금 55곳이다. 수천 곳이 되면 이름으로 찾는 조건과 쪽을 더한다
        return jdbc.sql(SELECT + "ORDER BY p.name, p.id").query(AdminPlace.class).list();
    }

    /**
     * name, address, state 가운데 보낸 값만 고친다. 지금과 같은 값은 기록도 남기지 않는다.
     * 주소를 고쳐도 좌표는 그대로다. 촬영 사실도 바뀌지 않는다.
     */
    @PatchMapping("/{id}")
    @Transactional
    public AdminPlace update(@PathVariable int id, @RequestBody Map<String, Object> body) {
        // 두 관리자가 함께 고쳐도 이전 값이 맞게 적히도록 잠그고 다음 문장에서 읽는다
        jdbc.sql("SELECT id FROM places WHERE id = ? FOR UPDATE").param(id).query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!Set.of("name", "address", "state").containsAll(body.keySet()) || body.isEmpty()) {
            throw bad("이름, 주소, 상태만 고칠 수 있다");
        }
        AdminPlace now = find(id);
        if (body.containsKey("name")) {
            String name = clean(body.get("name"), 200);
            if (name == null) {
                throw bad("이름을 비울 수 없다");
            }
            set("places", "name", id, name);
        }
        if (body.containsKey("address")) {
            String address = clean(body.get("address"), 300);
            if (!Objects.equals(address, now.address())) {
                // 자세한 주소를 넣으면 바로 공개된다. 승인한 동 이름까지만 있어야 한다 (docs/11)
                if (!now.locationOpen()) {
                    throw bad("위치를 공개하지 않는 장소의 주소는 고칠 수 없다");
                }
                set("places", "address", id, address);
                // 새 주소를 적었으니 "옛 행정구역 이름" 표시를 뗀다
                set("places", "needs_new_address", id, false);
            }
        }
        if (body.containsKey("state") && !now.state().equals(body.get("state"))) {
            changeState(id, now, body.get("state"));
        }
        return find(id);
    }

    private void changeState(int id, AdminPlace now, Object state) {
        boolean gone = GONE.equals(state);
        if (!gone && !(state instanceof String access && ACCESS.contains(access))) {
            throw bad("없는 상태다");
        }
        jdbc.sql("""
                INSERT INTO place_status (place_id, existence, access, business) VALUES (?, '모름', '모름', '모름')
                ON CONFLICT DO NOTHING
                """).param(id).update();
        // 숨긴 장소는 상태를 고쳐도 숨긴 채로 둔다
        if (!now.hidden()) {
            set("places", "visibility", id, gone ? GONE : "보임");
        }
        if (gone) {
            set("place_status", "existence", id, "없어짐");
            return;
        }
        if (now.state().equals(GONE)) {
            set("place_status", "existence", id, "있음");
        }
        set("place_status", "access", id, state);
    }

    /** 값이 다를 때만 고치고 기록한다. table과 column에는 이 파일에 적은 이름만 넣는다. 사용자가 보낸 글자를 넣으면 안 된다. */
    private void set(String table, String column, int id, Object value) {
        String key = table.equals("places") ? "id" : "place_id";
        String old = jdbc.sql("SELECT " + column + "::text FROM " + table + " WHERE " + key + " = ?").param(id)
                .query((row, n) -> new String[] {row.getString(1)}).single()[0];
        String text = value == null ? null : value.toString();
        if (Objects.equals(old, text)) {
            return;
        }
        jdbc.sql("UPDATE " + table + " SET " + column + " = ? WHERE " + key + " = ?").params(value, id).update();
        jdbc.sql("""
                INSERT INTO change_logs (user_id, table_name, row_id, column_name, old_value, new_value)
                VALUES (?, ?, ?, ?, ?, ?)
                """).params(currentUser.get().getId(), table, id, column, old, text).update();
    }

    private AdminPlace find(int id) {
        return jdbc.sql(SELECT + "WHERE p.id = ?").param(id).query(AdminPlace.class).single();
    }

    /** 앞뒤 공백을 뺀 한 줄. 보이는 글자가 없으면 null이다. 글자가 아니거나, DB에 넣을 수 없거나, 너무 길면 400이다. */
    private static String clean(Object input, int max) {
        if (input != null && !(input instanceof String)) {
            throw bad("글자가 아니다");
        }
        String text = input == null ? "" : ((String) input).replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        if (text.matches("(?s).*[\\p{Cc}\\p{Cs}].*") || text.length() > max) {
            throw bad("한 줄에 " + max + "자까지다");
        }
        return text.matches("[\\s\\p{Z}\\p{Cf}]*") ? null : text;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
