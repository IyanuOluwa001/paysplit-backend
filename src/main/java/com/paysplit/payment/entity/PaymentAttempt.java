package com.paysplit.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Written BEFORE calling the provider (transaction 1) and completed after (transaction 2), so a crash in between is visible. */
@Entity
@Table(name = "payment_attempts")
public class PaymentAttempt {
    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID paymentId;
    private int attemptNo;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AttemptKind kind;
    @Column(nullable = false)
    private String idempotencyKey;
    private String outcome;
    private String providerStatus;
    private String error;
    @Column(nullable = false)
    private Instant startedAt;
    private Instant finishedAt;

    protected PaymentAttempt() {}

    public PaymentAttempt(UUID paymentId, int attemptNo, AttemptKind kind, String idempotencyKey, Instant now) {
        this.id = UUID.randomUUID();
        this.paymentId = paymentId;
        this.attemptNo = attemptNo;
        this.kind = kind;
        this.idempotencyKey = idempotencyKey;
        this.startedAt = now;
    }

    public void finish(String outcome, String providerStatus, String error, Instant now) {
        this.outcome = outcome;
        this.providerStatus = providerStatus;
        this.error = error == null ? null : error.substring(0, Math.min(error.length(), 255));
        this.finishedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getPaymentId() { return paymentId; }
    public int getAttemptNo() { return attemptNo; }
    public AttemptKind getKind() { return kind; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getOutcome() { return outcome; }
    public String getProviderStatus() { return providerStatus; }
    public String getError() { return error; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
}
