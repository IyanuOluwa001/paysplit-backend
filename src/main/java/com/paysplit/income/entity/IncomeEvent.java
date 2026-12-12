package com.paysplit.income.entity;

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

/** A verified simulated salary credit. (source, externalReference) is unique: the same notification counts once. */
@Entity
@Table(name = "income_events")
public class IncomeEvent {
    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID userId;
    @Column(nullable = false)
    private String source;
    @Column(nullable = false)
    private String externalReference;
    @Column(nullable = false)
    private BigDecimal amount;
    @Column(nullable = false)
    private String currency;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IncomeStatus status;
    private String statusReason;
    @Column(nullable = false)
    private Instant receivedAt;
    @Column(nullable = false)
    private Instant updatedAt;
    @Version
    private Long version;

    protected IncomeEvent() {}

    public void setStatus(IncomeStatus status, String reason, Instant now) {
        this.status = status;
        this.statusReason = reason;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getSource() { return source; }
    public String getExternalReference() { return externalReference; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public IncomeStatus getStatus() { return status; }
    public String getStatusReason() { return statusReason; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
