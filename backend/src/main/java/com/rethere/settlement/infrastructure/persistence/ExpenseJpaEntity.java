package com.rethere.settlement.infrastructure.persistence;

import com.rethere.settlement.domain.model.Expense;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "expenses")
class ExpenseJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private int tripId;
    private String name;
    private int amount;
    private Integer payerId;
    private LocalDate spentOn;
    private String memo;
    private int createdBy;
    private Instant updatedAt;

    protected ExpenseJpaEntity() {
    }

    ExpenseJpaEntity(Expense expense, int createdBy, Instant now) {
        tripId = expense.tripId();
        name = expense.name();
        amount = expense.amount();
        payerId = expense.payerId();
        spentOn = expense.spentOn();
        memo = expense.memo();
        this.createdBy = createdBy;
        updatedAt = now;
    }

    Expense toDomain() {
        return Expense.restore(id, tripId, name, amount, payerId, spentOn, memo);
    }
}
