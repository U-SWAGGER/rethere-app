package com.rethere.settlement.domain.repository;

import com.rethere.settlement.domain.model.Expense;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ExpenseRepository {

    /** 나중에 적은 것부터다. */
    List<Expense> findByTrip(int tripId);

    /** 저장이 끝날 때까지 줄을 잠근다. 두 사람이 서로 다른 값을 함께 고쳐도 둘 다 남는다. */
    Optional<Expense> findForUpdate(int tripId, int id);

    /** @param createdBy 적은 사람의 일행 번호 @return 저장한 지출 */
    Expense add(Expense expense, int createdBy, Instant now);

    void update(Expense expense, Instant now);

    /** @return 지웠는지. 이 여행의 지출이 아니면 거짓이다 */
    boolean remove(int tripId, int id);

    boolean existsInTrip(int tripId);

    boolean existsByPayer(int memberId);

    /** 바로 DB에 적는다. 부른 쪽이 이어서 fromId의 줄을 지울 수 있다. */
    void changePayer(int fromId, int toId);
}
