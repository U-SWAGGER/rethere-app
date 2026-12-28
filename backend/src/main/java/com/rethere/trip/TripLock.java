package com.rethere.trip;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 여행에 딸린 것을 저장하기 전에 여행의 줄을 먼저 잠근다. 지출, 메모, 일정, 일행 관리가 함께 쓴다.
 *
 * <p>지출, 메모, 일행의 줄보다 먼저 불러야 한다. 순서가 다르면 서로 기다리다 멈춘다(데드락). 자세한 것은 docs/18에 있다.
 */
@Component
public class TripLock {

    private final JdbcClient jdbc;
    private final TripAccess access;

    TripLock(JdbcClient jdbc, TripAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    /**
     * 여행을 잠그고, 잠근 다음 문장에서 권한을 다시 본다. 기다리는 사이에 나갔거나 여행이 지워졌으면 404다.
     *
     * <p>잠금은 트랜잭션이 끝날 때 풀린다. 부르는 쪽이 여기부터 저장까지를 READ_COMMITTED 트랜잭션 하나로 묶어야 한다.
     * REPEATABLE_READ면 기다리기 전의 권한이 보이는데, 이것은 여기서 막지 못한다.
     *
     * @return 나의 일행 번호(trip_members)
     * @throws org.springframework.transaction.IllegalTransactionStateException 트랜잭션 없이 부르면. 잠그자마자 풀려서 소용이 없다
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int requireMember(int tripId) {
        // 일행이 아닌 사람이 남의 여행을 잠그지 못하게 먼저 본다
        access.requireMember(tripId);
        jdbc.sql("SELECT id FROM trips WHERE id = ? FOR NO KEY UPDATE").param(tripId).query(Integer.class).optional();
        return access.requireMember(tripId);
    }
}
