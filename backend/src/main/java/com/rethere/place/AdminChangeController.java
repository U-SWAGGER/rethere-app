package com.rethere.place;

import com.rethere.global.access.AdminAccess;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 관리자가 고친 기록을 보고 되돌린다. 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다.
 *
 * <p>change_logs는 칸마다 한 줄이지만 여기서는 화면의 항목({@link Field})으로 묶는다. "없어진 촬영지"처럼 함께 바뀐 칸을
 * 따로 되돌리면 상태가 어긋나기 때문이다. 고치기 전과 뒤의 값은 지금 값에서 기록을 거꾸로 따라가며 구한다.
 */
@RestController
@RequestMapping("/api/admin/changes")
class AdminChangeController {

    /** 항목과 그것을 이루는 칸. 좌표를 지운 것은 LOCATION에 딸린 일이라 따로 보여주지 않는다. */
    enum Field {
        NAME("name"), ADDRESS("address", "needs_new_address"), STATE("visibility", "existence", "access"),
        LOCATION("location_visibility"), NOTICE("notice"), CHECK("check_icon");

        private final List<String> columns;

        Field(String... columns) {
            this.columns = List.of(columns);
        }

        /** 위치 공개와 안내는 위치를 다시 드러낼 수 있어서 되돌리지 않는다. 장소 자료에서 새로 바꾼다. */
        private boolean undoable() {
            return this == NAME || this == ADDRESS || this == STATE || this == CHECK;
        }
    }

    private static final String HAS_OFFICIAL = "has_official";

    private final JdbcClient jdbc;
    private final PlaceEdits edits;
    private final AdminAccess access;

    AdminChangeController(JdbcClient jdbc, PlaceEdits edits, AdminAccess access) {
        this.jdbc = jdbc;
        this.edits = edits;
        this.access = access;
    }

    /**
     * @param who 고친 사람의 이름. 탈퇴했으면 null이다
     * @param before 고치기 전의 값. 비어 있었으면 null이다. STATE는 장소 자료의 state와 같은 값이고, CHECK는 없음, 자동, 관리자다
     * @param masked 위치를 숨기면서 값을 지워서 되돌릴 수 없다
     * @param canUndo 되돌릴 수 있고, 되돌리면 지금과 달라진다
     */
    record Change(int id, Instant changedAt, String who, Field field, String before, String after, boolean masked,
            boolean canUndo) {
    }

    private record Log(int id, Integer userId, String who, Instant changedAt, String columnName, String oldValue) {
    }

    /** 묶은 기록 하나와, 그때의 앞뒤 값. 값은 칸 이름으로 찾는다. */
    private record Step(Log first, Field field, Map<String, String> before, Map<String, String> after) {
    }

    /** 최근에 고친 것부터 준다. */
    @GetMapping
    List<Change> list(@RequestParam int placeId) {
        Map<String, String> now = current(placeId);
        List<Step> steps = steps(placeId, now);
        access.members(steps.stream().map(s -> s.first().userId()).toList());
        return steps.stream().map(s -> {
            String before = text(s.field(), s.before());
            String after = text(s.field(), s.after());
            return new Change(s.first().id(), s.first().changedAt(), s.first().who(), s.field(), before, after,
                    masked(s), canUndo(s, now) && !same(s.field(), s.before(), now));
        }).toList();
    }

    /**
     * 이전 값으로 되돌린다. 되돌린 것도 새 기록으로 남는다.
     * 그 뒤에 또 고친 값이면 409이고 아무것도 바뀌지 않는다. 그래도 되돌리려면 force를 참으로 보낸다. 되돌릴 수 없는 기록이면 400이다.
     */
    @PostMapping("/{id}/undo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void undo(@PathVariable int id, @RequestParam(defaultValue = "false") boolean force) {
        int placeId = jdbc.sql("SELECT row_id FROM change_logs WHERE id = ? AND table_name IN ('places', 'place_status')")
                .param(id).query(Integer.class).optional().orElseThrow(AdminChangeController::notFound);
        edits.lock(placeId);
        Map<String, String> now = current(placeId);
        Step step = steps(placeId, now).stream().filter(s -> s.first().id() == id).findFirst()
                .orElseThrow(AdminChangeController::notFound);
        if (!canUndo(step, now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "되돌릴 수 없는 기록이다");
        }
        if (!force && !same(step.field(), step.after(), now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "그 뒤에 또 고쳤다");
        }
        for (String column : step.field().columns) {
            String value = step.before().get(column);
            // 숨긴 장소는 상태를 되돌려도 숨긴 채로 둔다
            if (column.equals("visibility") && "숨김".equals(now.get(column))) {
                continue;
            }
            boolean status = column.equals("existence") || column.equals("access");
            edits.set(status ? "place_status" : "places", column, placeId,
                    column.equals("needs_new_address") ? Boolean.valueOf(value) : value);
        }
    }

    private static boolean canUndo(Step s, Map<String, String> now) {
        // 위치를 공개하지 않는 곳에 전의 자세한 주소를 되살리면 바로 공개된다
        boolean safe = s.field() != Field.ADDRESS || "EXACT".equals(now.get("location_visibility"));
        // 그사이 공식 자료가 생기거나 없어졌으면 전의 확인 아이콘이 지금은 맞지 않는다
        boolean fits = s.field() != Field.CHECK || PlaceEdits.allowed(Place.Check.of(s.before().get("check_icon")),
                Boolean.parseBoolean(now.get(HAS_OFFICIAL)));
        return s.field().undoable() && safe && fits && !masked(s);
    }

    private static boolean masked(Step s) {
        return s.field() == Field.ADDRESS && (PlaceEdits.MASKED.equals(s.before().get("address"))
                || PlaceEdits.MASKED.equals(s.after().get("address")));
    }

    private static boolean same(Field field, Map<String, String> a, Map<String, String> b) {
        return field.columns.stream().allMatch(c -> Objects.equals(a.get(c), b.get(c)));
    }

    private static String text(Field field, Map<String, String> values) {
        if (field == Field.STATE) {
            boolean gone = "없어진 촬영지".equals(values.get("visibility")) || "없어짐".equals(values.get("existence"));
            return gone ? "없어진 촬영지" : values.get("access");
        }
        return values.get(field.columns.getFirst());
    }

    /** 최근 것부터. 한 번에 저장한 것은 고친 시각이 같으므로 시각과 항목으로 묶는다. */
    private List<Step> steps(int placeId, Map<String, String> now) {
        Map<String, List<Log>> groups = new LinkedHashMap<>();
        for (Log log : logs(placeId)) {
            for (Field field : Field.values()) {
                if (field.columns.contains(log.columnName())) {
                    groups.computeIfAbsent(log.changedAt() + " " + log.userId() + " " + field.name(),
                            k -> new ArrayList<>()).add(log);
                }
            }
        }
        List<Step> steps = new ArrayList<>();
        Map<String, String> values = new HashMap<>(now);
        groups.forEach((key, group) -> {
            Map<String, String> after = new HashMap<>(values);
            // 최근 것부터 있으므로, 한 칸을 두 번 고쳤으면 가장 처음의 이전 값이 남는다
            group.forEach(log -> values.put(log.columnName(), log.oldValue()));
            steps.add(new Step(group.getLast(), Field.valueOf(key.substring(key.lastIndexOf(' ') + 1)),
                    new HashMap<>(values), after));
        });
        return steps;
    }

    private List<Log> logs(int placeId) {
        return jdbc.sql("""
                SELECT l.id, l.user_id, u.nickname AS who, l.changed_at, l.column_name, l.old_value
                FROM change_logs l LEFT JOIN users u ON u.id = l.user_id
                WHERE l.table_name IN ('places', 'place_status') AND l.row_id = ? ORDER BY l.id DESC
                """).param(placeId).query(Log.class).list();
    }

    /** 지금 값. 칸 이름으로 찾는다. 없는 장소면 404다. */
    private Map<String, String> current(int placeId) {
        return jdbc.sql("""
                SELECT p.name, p.address, p.needs_new_address::text AS needs_new_address, p.visibility,
                       p.location_visibility, p.notice, p.check_icon, COALESCE(s.existence, '모름') AS existence,
                       COALESCE(s.access, '모름') AS access, (%s)::text AS has_official
                FROM places p LEFT JOIN place_status s ON s.place_id = p.id WHERE p.id = ?
                """.formatted(PlaceEdits.HAS_OFFICIAL)).param(placeId).query((row, n) -> {
                    Map<String, String> values = new HashMap<>();
                    for (Field field : Field.values()) {
                        for (String column : field.columns) {
                            values.put(column, row.getString(column));
                        }
                    }
                    values.put(HAS_OFFICIAL, row.getString(HAS_OFFICIAL));
                    return values;
                }).optional().orElseThrow(AdminChangeController::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
