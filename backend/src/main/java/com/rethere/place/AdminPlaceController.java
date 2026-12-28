package com.rethere.place;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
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
                   s.last_checked_on, p.location_visibility, p.notice, p.visibility = '숨김' AS hidden
            FROM places p LEFT JOIN place_status s ON s.place_id = p.id
            """;

    private static final String EXACT = "EXACT";
    private static final String AREA_ONLY = "AREA_ONLY";
    // 마지막만 동, 가, 읍, 면, 리다. "종로3가"처럼 가 앞에는 숫자가 있어야 한다. 없으면 "상가"도 통과한다
    private static final Pattern AREA = Pattern.compile(
            "([가-힣]{1,10}(도|시|군|구|읍|면) )*[가-힣]{1,10}(\\d{0,2}동|\\d{1,2}가|읍|면|리)");

    private final JdbcClient jdbc;
    private final PlaceEdits edits;

    AdminPlaceController(JdbcClient jdbc, PlaceEdits edits) {
        this.jdbc = jdbc;
        this.edits = edits;
    }

    /**
     * @param state 자유, 유료·예약, 사유지, 통제, 불가, 모름, 없어진 촬영지 가운데 하나
     * @param lastCheckedOn 리뷰로 확인한 날. 없으면 null이고, 방문 가능한지와는 상관없다
     * @param locationVisibility EXACT, AREA_ONLY, HIDDEN 가운데 하나. EXACT일 때만 PATCH로 주소를 고친다
     * @param notice 안내. EXACT가 아닌데 비어 있으면 장소가 화면에 나오지 않는다
     */
    record AdminPlace(Integer id, String name, String address, String state, LocalDate lastCheckedOn,
            String locationVisibility, String notice, boolean hidden) {
    }

    /** address는 AREA_ONLY일 때만, notice는 EXACT가 아닐 때만 쓴다. */
    record Location(String visibility, String address, String notice) {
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
        edits.lock(id);
        if (!Set.of("name", "address", "state").containsAll(body.keySet()) || body.isEmpty()) {
            throw bad("이름, 주소, 상태만 고칠 수 있다");
        }
        AdminPlace now = find(id);
        if (body.containsKey("name")) {
            String name = clean(body.get("name"), 200);
            if (name == null) {
                throw bad("이름을 비울 수 없다");
            }
            edits.set("places", "name", id, name);
        }
        if (body.containsKey("address")) {
            String address = clean(body.get("address"), 300);
            if (!Objects.equals(address, now.address())) {
                // 자세한 주소를 넣으면 바로 공개된다. 승인한 동 이름까지만 있어야 한다 (docs/11)
                if (!now.locationVisibility().equals(EXACT)) {
                    throw bad("위치를 공개하지 않는 장소의 주소는 고칠 수 없다");
                }
                edits.set("places", "address", id, address);
                // 새 주소를 적었으니 "옛 행정구역 이름" 표시를 뗀다
                edits.set("places", "needs_new_address", id, false);
            }
        }
        if (body.containsKey("state") && !now.state().equals(body.get("state"))) {
            changeState(id, now, body.get("state"));
        }
        return find(id);
    }

    /**
     * 위치 공개를 바꾼다. EXACT가 아니게 하면 장소와 장면의 좌표, 자세한 주소를 지우고 이력에도 남기지 않는다. 되돌릴 수 없다.
     * EXACT로 바꿔도 지운 주소와 좌표는 돌아오지 않는다. 별칭, 장면 설명, 출처는 지우지 않는다. 다른 API가 내보내지 않는다.
     */
    @PutMapping("/{id}/location")
    @Transactional
    public AdminPlace changeLocation(@PathVariable int id, @RequestBody Location request) {
        edits.lock(id);
        String next = request.visibility();
        if (next == null || !Set.of(EXACT, AREA_ONLY, "HIDDEN").contains(next)) {
            throw bad("없는 위치 공개 값이다");
        }
        if (next.equals(EXACT)) {
            edits.set("places", "location_visibility", id, EXACT);
            return find(id);
        }
        String address = next.equals(AREA_ONLY) ? cleanArea(request.address()) : null;
        String notice = clean(request.notice(), 300);

        // 장소의 좌표가 남아 있으면 DB가 거절한다. 장면의 좌표는 DB가 막지 못하므로 빠뜨리지 않는다
        String myScenes = "appearance_id IN (SELECT id FROM appearances WHERE place_id = :place)";
        for (String column : new String[] {"latitude", "longitude"}) {
            edits.erase("places", column, "id = :place", id);
            edits.erase("scenes", column, myScenes, id);
        }
        if (!Objects.equals(address, find(id).address())) {
            edits.erase("places", "address", "id = :place", id);
            jdbc.sql("UPDATE places SET address = ?, needs_new_address = false WHERE id = ?").params(address, id).update();
        }
        // 위치를 공개하던 때 고친 기록에도 자세한 값이 있다
        jdbc.sql("""
                UPDATE change_logs SET old_value = CASE WHEN old_value IS NOT NULL THEN :masked END,
                    new_value = CASE WHEN new_value IS NOT NULL THEN :masked END
                WHERE column_name IN ('address', 'latitude', 'longitude') AND (table_name = 'places' AND row_id = :place
                    OR table_name = 'scenes' AND row_id IN (SELECT id FROM scenes WHERE %s))
                """.formatted(myScenes)).param("masked", PlaceEdits.MASKED).param("place", id).update();
        edits.set("places", "notice", id, notice);
        edits.set("places", "location_visibility", id, next);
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
            edits.set("places", "visibility", id, gone ? GONE : "보임");
        }
        if (gone) {
            edits.set("place_status", "existence", id, "없어짐");
            return;
        }
        if (now.state().equals(GONE)) {
            edits.set("place_status", "existence", id, "있음");
        }
        edits.set("place_status", "access", id, state);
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

    /**
     * 시·군·구와 동 이름만 있는 주소. 막을 것을 찾지 않고 받을 모양을 정해 둔다. 막을 것을 찾으면 "가짜동12-3"이나
     * "가짜맨션 가동"처럼 빠져나간다. 동 이름처럼 생긴 건물 이름은 구분하지 못하므로 사람의 확인을 대신하지는 못한다.
     */
    private static String cleanArea(String input) {
        String area = clean(input == null ? null : input.replaceAll("[\\s\\p{Z}]+", " "), 300);
        if (area == null || !AREA.matcher(area).matches()) {
            throw bad("주소는 동 이름까지만 적는다");
        }
        return area;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
