package com.rethere.settlement.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ExpenseJpaRepository extends JpaRepository<ExpenseJpaEntity, Integer> {

    List<ExpenseJpaEntity> findByTripIdOrderByIdDesc(int tripId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ExpenseJpaEntity> findByIdAndTripId(int id, int tripId);

    boolean existsByTripId(int tripId);

    boolean existsByPayerId(int payerId);

    @Modifying
    @Query("UPDATE ExpenseJpaEntity e SET e.name = :name, e.amount = :amount, e.payerId = :payerId,"
            + " e.spentOn = :spentOn, e.memo = :memo, e.updatedAt = :now WHERE e.id = :id")
    void change(int id, String name, int amount, Integer payerId, LocalDate spentOn, String memo, Instant now);

    @Modifying
    @Query("UPDATE ExpenseJpaEntity e SET e.payerId = :toId WHERE e.payerId = :fromId")
    void changePayer(int fromId, int toId);

    @Modifying
    @Query("DELETE FROM ExpenseJpaEntity e WHERE e.id = :id AND e.tripId = :tripId")
    int remove(int id, int tripId);
}
