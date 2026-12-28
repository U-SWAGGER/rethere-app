package com.rethere.settlement.infrastructure.persistence;

import com.rethere.settlement.domain.model.Expense;
import com.rethere.settlement.domain.repository.ExpenseRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * 엔티티를 JPA에 맡겨 두지 않는다. 읽거나 넣으면 바로 떼어 내고, 고치기와 지우기는 그 자리에서 SQL이 된다.
 * 맡겨 두면 저장이 트랜잭션 끝으로 밀리고, 같은 트랜잭션에서 다시 읽을 때 잠그기 전의 값이 나올 수 있다.
 */
@Repository
class ExpenseRepositoryAdapter implements ExpenseRepository {

    private final ExpenseJpaRepository jpa;
    private final EntityManager entities;

    ExpenseRepositoryAdapter(ExpenseJpaRepository jpa, EntityManager entities) {
        this.jpa = jpa;
        this.entities = entities;
    }

    @Override
    public List<Expense> findByTrip(int tripId) {
        return jpa.findByTripIdOrderByIdDesc(tripId).stream().map(this::detach).toList();
    }

    @Override
    public Optional<Expense> findForUpdate(int tripId, int id) {
        return jpa.findByIdAndTripId(id, tripId).map(this::detach);
    }

    @Override
    public Expense add(Expense expense, int createdBy, Instant now) {
        return detach(jpa.saveAndFlush(new ExpenseJpaEntity(expense, createdBy, now)));
    }

    @Override
    public void update(Expense expense, Instant now) {
        jpa.change(expense.id(), expense.name(), expense.amount(), expense.payerId(), expense.spentOn(), expense.memo(),
                now);
    }

    @Override
    public boolean remove(int tripId, int id) {
        return jpa.remove(id, tripId) > 0;
    }

    @Override
    public boolean existsInTrip(int tripId) {
        return jpa.existsByTripId(tripId);
    }

    @Override
    public boolean existsByPayer(int memberId) {
        return jpa.existsByPayerId(memberId);
    }

    @Override
    public void changePayer(int fromId, int toId) {
        jpa.changePayer(fromId, toId);
    }

    private Expense detach(ExpenseJpaEntity entity) {
        entities.detach(entity);
        return entity.toDomain();
    }
}
