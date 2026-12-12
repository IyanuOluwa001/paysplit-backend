package com.paysplit.execution.entity;

import com.paysplit.destination.entity.TargetKind;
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

/** One share of one execution, going to one destination. */
@Entity
@Table(name = "allocations")
public class Allocation {
    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID executionId;
    @Column(nullable = false)
    private UUID userId;
    @Column(nullable = false)
    private UUID snapshotId;
    @Column(nullable = false)
    private UUID destinationId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TargetKind targetKind;
    private UUID portfolioId;
    @Column(nullable = false)
    private BigDecimal amount;
    @Column(nullable = false)
    private String currency;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AllocationStatus status;
    private String statusReason;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;
    @Version
    private Long version;

    protected Allocation() {}

    public Allocation(UUID executionId, UUID userId, ExecutionRuleSnapshot snap, BigDecimal amount,
                      AllocationStatus status, String reason, Instant now) {
        this.id = UUID.randomUUID();
        this.executionId = executionId;
        this.userId = userId;
        this.snapshotId = snap.getId();
        this.destinationId = snap.getDestinationId();
        this.targetKind = snap.getTargetKind();
        this.portfolioId = snap.getPortfolioId();
        this.amount = amount;
        this.currency = "NGN";
        this.status = status;
        this.statusReason = reason;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void setStatus(AllocationStatus status, String reason, Instant now) {
        this.status = status;
        this.statusReason = reason;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getExecutionId() { return executionId; }
    public UUID getUserId() { return userId; }
    public UUID getSnapshotId() { return snapshotId; }
    public UUID getDestinationId() { return destinationId; }
    public TargetKind getTargetKind() { return targetKind; }
    public UUID getPortfolioId() { return portfolioId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public AllocationStatus getStatus() { return status; }
    public String getStatusReason() { return statusReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
