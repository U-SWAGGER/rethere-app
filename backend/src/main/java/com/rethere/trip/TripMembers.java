package com.rethere.trip;

import com.rethere.trip.application.usecase.TripMemberQueryUseCase;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 정산에 여는 문. 여행을 4계층으로 옮길 때(#160) SQL은 infrastructure로 간다. */
@Component
class TripMembers implements TripMemberQueryUseCase {

    /** 일행의 이름. p는 trip_members, u는 users다. */
    static final String NAME = "COALESCE(u.nickname, p.name, '탈퇴한 일행')";
    /** 정산에 넣는 일행. p는 trip_members다. 정산 버전을 올리는 DB 트리거의 조건과 같아야 한다 (docs/18) */
    static final String IN_SETTLEMENT = "p.status <> 'INVITED' AND p.in_settlement";

    private final JdbcClient jdbc;
    private final TripAccess access;
    private final TripLock lock;

    TripMembers(JdbcClient jdbc, TripAccess access, TripLock lock) {
        this.jdbc = jdbc;
        this.access = access;
        this.lock = lock;
    }

    @Override
    public int requireMember(int tripId) {
        return access.requireMember(tripId);
    }

    @Override
    public int lockAsMember(int tripId) {
        return lock.requireMember(tripId);
    }

    @Override
    public boolean lockInSettlement(int tripId, int memberId) {
        return jdbc.sql("SELECT p.id FROM trip_members p WHERE p.id = ? AND p.trip_id = ? AND %s FOR SHARE"
                .formatted(IN_SETTLEMENT)).params(memberId, tripId).query(Integer.class).optional().isPresent();
    }

    @Override
    public long settlementRevision(int tripId) {
        return jdbc.sql("SELECT settlement_revision FROM trips WHERE id = ?").param(tripId).query(Long.class).single();
    }

    @Override
    public List<TripMemberView> members(int tripId) {
        return jdbc.sql("""
                SELECT p.id, %s AS name, p.status, %s AS in_settlement
                FROM trip_members p LEFT JOIN users u ON u.id = p.user_id
                WHERE p.trip_id = ? ORDER BY p.id
                """.formatted(NAME, IN_SETTLEMENT)).param(tripId).query(TripMemberView.class).list();
    }
}
