package com.paysplit.payment.entity;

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

/**
 * A transfer of one allocation to an external account. One payment per allocation (unique).
 * idempotencyKey is the reference the provider sees: it stays the same while the outcome is uncertain,
 * and changes only after a confirmed terminal failure, when the user asks for a retry (generation + 1).
 */
@Entity
@Table(name = "payments")
public class Payment {
    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID allocationId;
    @Column(nullable = false)
    private UUID executionId;
    @Column(nullable = false)
    private UUID userId;
    @Column(nullable = false)
    private UUID destinationId;
    @Column(nullable = false)
    private BigDecimal amount;
    @Column(nullable = false)
    private String currency;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;
    @Column(nullable = false)
    private String idempotencyKey;
    private int generation;
    private int attemptCount;
    private String failureCode;
    private String failureReason;
    private boolean manualReview;
    private Instant lastCheckedAt;
    private Instant completedAt;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;
    @Version
    private Long version;

    protected Payment() {}

    public Payment(UUID allocationId, UUID executionId, UUID userId, UUID destinationId, BigDecimal amount, Instant now) {
        this.id = UUID.randomUUID();
        this.allocationId = allocationId;
        this.executionId = executionId;
        this.userId = userId;
        this.destinationId = destinationId;
        this.amount = amount;
        this.currency = "NGN";
        this.status = PaymentStatus.CREATED;
        this.generation = 1;
        this.idempotencyKey = keyFor(id, generation);
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static String keyFor(UUID paymentId, int generation) {
        return "PSP-" + paymentId + "-" + generation;
    }

    public void moveTo(PaymentStatus next, Instant now) {
        this.status = next;
        this.updatedAt = now;
        if (next.isFinal()) {
            this.completedAt = now;
        }
    }

    public void fail(String code, String reason, Instant now) {
        this.failureCode = code;
        this.failureReason = reason;
        moveTo(PaymentStatus.FAILED, now);
    }

    public int nextAttemptNo() {
        return ++attemptCount;
    }

    /** New provider reference: only after a confirmed terminal failure. */
    public void startNewGeneration(Instant now) {
        this.generation++;
        this.idempotencyKey = keyFor(id, generation);
        this.failureCode = null;
        this.failureReason = null;
        this.manualReview = false;
        this.completedAt = null;
        moveTo(PaymentStatus.CREATED, now);
    }

    public void flagForManualReview(String reason, Instant now) {
        this.manualReview = true;
        this.failureReason = reason;
        this.updatedAt = now;
    }

    public void checked(Instant now) { this.lastCheckedAt = now; }

    public UUID getId() { return id; }
    public UUID getAllocationId() { return allocationId; }
    public UUID getExecutionId() { return executionId; }
    public UUID getUserId() { return userId; }
    public UUID getDestinationId() { return destinationId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public PaymentStatus getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public int getGeneration() { return generation; }
    public int getAttemptCount() { return attemptCount; }
    public String getFailureCode() { return failureCode; }
    public String getFailureReason() { return failureReason; }
    public boolean isManualReview() { return manualReview; }
    public Instant getLastCheckedAt() { return lastCheckedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
