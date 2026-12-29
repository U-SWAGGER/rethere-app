package com.rethere.trip;

import com.rethere.user.CurrentUser;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 지금 요청을 보낸 사람이 이 여행에 권한이 있는지 본다. 일정, 정산, 메모, 일행은 요청마다 이것으로만 확인한다.
 * 참여한 일행만 통과한다. 초대만 받은 사람, 나간 사람, 친구, 관리자는 통과하지 못한다.
 */
@Component
public class TripAccess {

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    TripAccess(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    private record Member(Integer id, boolean owner) {
    }

    /**
     * 여행을 볼 수 있는가. 볼 수 없거나, 지웠거나, 없는 여행이면 모두 404라서 여행이 있는지도 알 수 없다.
     *
     * @return 나의 일행 번호(trip_members). 사용자 번호가 아니다
     */
    public int requireMember(int tripId) {
        return find(tripId).id();
    }

    /**
     * 만든 사람인가. 볼 수 없으면 404, 만든 사람이 아닌 일행이면 403이다.
     *
     * @return 나의 일행 번호(trip_members). 사용자 번호가 아니다
     */
    public int requireOwner(int tripId) {
        Member me = find(tripId);
        if (!me.owner()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "만든 사람만 할 수 있다");
        }
        return me.id();
    }

    /** 이 여행을 볼 수 있는 사용자의 번호. 정지한 사람은 뺀다. 지운 여행이면 아무도 없다. 요청이 아니라 열어 둔 연결을 확인할 때 쓴다. */
    Set<Integer> memberUserIds(int tripId) {
        return jdbc.sql("""
                SELECT m.user_id FROM trip_members m JOIN trips t ON t.id = m.trip_id JOIN users u ON u.id = m.user_id
                WHERE t.id = ? AND t.deleted_at IS NULL AND m.status = 'JOINED' AND u.blocked_at IS NULL
                """).param(tripId).query(Integer.class).set();
    }

    private Member find(int tripId) {
        return jdbc.sql("""
                SELECT m.id, m.role = 'OWNER' AS owner
                FROM trip_members m JOIN trips t ON t.id = m.trip_id
                WHERE t.id = ? AND t.deleted_at IS NULL AND m.user_id = ? AND m.status = 'JOINED'
                """).params(tripId, currentUser.get().getId()).query(Member.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
