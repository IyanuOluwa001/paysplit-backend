package com.paysplit.execution.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One run of the split engine for one income event (unique per income event in the database). */
@Entity
@Table(name = "split_executions")
public class SplitExecution {
    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID incomeEventId;
    @Column(nullable = false)
    private UUID userId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExecutionStatus status;
    @Column(nullable = false)
    private BigDecimal incomeAmount;
    @Column(nullable = false)
    private BigDecimal totalAllocated;
    @Column(nullable = false)
    private BigDecimal unallocated;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;
    @Version
    private Long version;

    protected SplitExecution() {}

    public SplitExecution(UUID incomeEventId, UUID userId, BigDecimal incomeAmount, BigDecimal totalAllocated,
                          BigDecimal unallocated, Instant now) {
        this.id = UUID.randomUUID();
        this.incomeEventId = incomeEventId;
        this.userId = userId;
        this.status = ExecutionStatus.CREATED;
        this.incomeAmount = incomeAmount;
        this.totalAllocated = totalAllocated;
        this.unallocated = unallocated;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void setStatus(ExecutionStatus status, Instant now) {
        if (this.status != status) {
            this.status = status;
            this.updatedAt = now;
        }
    }

    public UUID getId() { return id; }
    public UUID getIncomeEventId() { return incomeEventId; }
    public UUID getUserId() { return userId; }
    public ExecutionStatus getStatus() { return status; }
    public BigDecimal getIncomeAmount() { return incomeAmount; }
    public BigDecimal getTotalAllocated() { return totalAllocated; }
    public BigDecimal getUnallocated() { return unallocated; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
