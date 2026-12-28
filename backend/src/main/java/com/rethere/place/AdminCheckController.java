package com.rethere.place;

import com.rethere.review.LastChecked;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 리뷰에서 "그대로예요"가 아닌 응답을 관리자가 보고 처리한다. 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다.
 * 응답은 참고 자료다. 장소의 상태는 관리자가 고른 것으로만 바뀐다 (docs/11).
 */
@RestController
@RequestMapping("/api/admin/checks")
class AdminCheckController {

    private final JdbcClient jdbc;
    private final PlaceEdits edits;
    private final LastChecked lastChecked;

    AdminCheckController(JdbcClient jdbc, PlaceEdits edits, LastChecked lastChecked) {
        this.jdbc = jdbc;
        this.edits = edits;
        this.lastChecked = lastChecked;
    }

    /**
     * @param state 장소의 지금 상태. 장소 자료의 state와 같은 값이다
     * @param open 장소 화면이 열리는가. 숨겼거나, 위치를 공개하지 않는데 안내가 없으면 거짓이다
     * @param answer CHANGED, GONE, WRONG_LOCATION, OTHER 가운데 하나
     * @param note "기타"에 적은 한 줄. 다른 응답이거나 쓴 사람이 탈퇴했으면 null이다
     * @param content 리뷰의 글. 없거나 리뷰를 지웠으면 null이다
     */
    record Check(int id, int placeId, String placeName, String state, boolean open, String answer, String note,
            String content, LocalDate checkedOn) {
    }

    private record Target(int placeId, String answer, boolean handled) {
    }

    /** 아직 처리하지 않은 것만, 먼저 들어온 것부터 준다. 리뷰를 지웠거나 쓴 사람이 탈퇴했어도 응답은 남아 있다 (docs/04 규칙 2). */
    @GetMapping
    List<Check> list() {
        return jdbc.sql("""
                SELECT c.id, c.place_id, p.name AS place_name, %s AS state,
                       p.visibility <> '숨김' AND (p.location_visibility = 'EXACT' OR COALESCE(p.notice, '') <> '') AS open,
                       c.answer, c.note, r.content, c.checked_on
                FROM status_checks c JOIN places p ON p.id = c.place_id LEFT JOIN place_status s ON s.place_id = p.id
                    LEFT JOIN reviews r ON r.id = c.review_id AND r.deleted_at IS NULL
                WHERE c.answer <> 'SAME' AND NOT c.handled ORDER BY c.id
                """.formatted(PlaceEdits.STATE)).query(Check.class).list();
    }

    /**
     * { "state": "통제" }면 장소를 그 상태로 바꾸고, 방문한 날을 마지막 확인일에 반영한다. { "state": null }이면 그대로 둔다.
     * 어느 쪽이든 처리한 것으로 남는다. 없는 번호는 404, 이미 처리했거나 그사이 "그대로예요"로 고친 응답은 409다.
     */
    @PostMapping("/{id}/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void resolve(@PathVariable int id, @RequestBody Map<String, Object> body) {
        // 칸을 빠뜨린 요청을 "그대로 두기"로 받지 않는다
        if (!body.keySet().equals(Set.of("state"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "상태만 보낸다");
        }
        // 확인 기록, 장소, 현재 상태의 순서로 잠근다. 리뷰 고치기도 확인 기록을 먼저 잠근다
        Target check = jdbc.sql("SELECT place_id, answer, handled FROM status_checks WHERE id = ? FOR UPDATE").param(id)
                .query(Target.class).optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (check.handled() || check.answer().equals("SAME")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "처리할 것이 없는 응답이다");
        }
        Object state = body.get("state");
        jdbc.sql("UPDATE status_checks SET handled = true, applied = ? WHERE id = ?").params(state != null, id).update();
        if (state != null) {
            edits.lock(check.placeId());
            edits.changeState(check.placeId(), state);
            lastChecked.refresh(check.placeId());
        }
    }
}
