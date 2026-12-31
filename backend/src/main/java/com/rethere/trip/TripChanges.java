package com.rethere.trip;

import com.rethere.settlement.domain.event.ExpenseChanged;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 여행의 변경 로그. 누가 어디에서 무엇을 했는지만 남긴다. 바뀐 내용은 저장하지도 내보내지도 않는다 (docs/02).
 * 여행 기록(TripLogController), 관리자의 변경 이력(ChangeLogs)과 다른 것이다.
 */
@RestController
public class TripChanges {

    enum Area { PLAN, MEMO, EXPENSE }

    enum Action { ADDED, EDITED, REMOVED }

    static final int SHOWN = 30;

    private final JdbcClient jdbc;
    private final TripAccess access;

    TripChanges(JdbcClient jdbc, TripAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    /** name은 한 사람의 지금 닉네임이다. 탈퇴했으면 null이다. at은 합친 것 가운데 마지막으로 한 때다. */
    record Change(Integer id, String name, Area area, Action action, OffsetDateTime at) {
    }

    /** 일행만 본다. 나중에 한 것부터 30줄까지 준다. */
    @GetMapping("/api/trips/{tripId}/changes")
    List<Change> list(@PathVariable int tripId) {
        access.requireMember(tripId);
        return jdbc.sql("""
                SELECT c.id, u.nickname AS name, c.area, c.action, c.changed_at AS at
                FROM trip_changes c JOIN trip_members m ON m.id = c.member_id LEFT JOIN users u ON u.id = m.user_id
                WHERE c.trip_id = ? ORDER BY c.changed_at DESC, c.id DESC LIMIT ?
                """).params(tripId, SHOWN).query(Change.class).list();
    }

    /**
     * 여행을 잠그고 저장한 곳에서 부른다. 같은 트랜잭션이라 저장이 취소되면 로그도 남지 않는다. member는 일행 번호(trip_members)다.
     * 같은 사람이 같은 일을 10분 안에 또 하면 줄을 더하지 않고 시각만 고친다. 그사이 다른 일을 했어도 합친다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(int tripId, int member, Area area, Action action) {
        // now()는 트랜잭션을 시작한 때라, 여행을 잠그려고 기다렸으면 먼저 저장한 사람보다 이르다
        int merged = jdbc.sql("""
                UPDATE trip_changes SET changed_at = clock_timestamp()
                WHERE trip_id = ? AND member_id = ? AND area = ? AND action = ?
                  AND changed_at > clock_timestamp() - INTERVAL '10 minutes'
                """).params(tripId, member, area.name(), action.name()).update();
        if (merged == 0) {
            jdbc.sql("""
                    INSERT INTO trip_changes (trip_id, member_id, area, action, changed_at)
                    VALUES (?, ?, ?, ?, clock_timestamp())
                    """).params(tripId, member, area.name(), action.name()).update();
        }
    }

    /** 정산은 여행의 표를 고치지 않고 이벤트로 알린다 (docs/20). */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(ExpenseChanged event) {
        record(event.tripId(), event.memberId(), Area.EXPENSE, Action.valueOf(event.action().name()));
    }
}
