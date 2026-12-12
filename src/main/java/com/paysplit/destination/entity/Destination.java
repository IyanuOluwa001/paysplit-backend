package com.paysplit.destination.entity;

import com.paysplit.splitengine.SplitRule;
import com.paysplit.splitengine.ValueType;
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
 * Where part of each salary goes: a user label (type), a value (cash or percentage of gross) and a target
 * (an external bank account or a PaySplit portfolio). The account number is stored only encrypted.
 */
@Entity
@Table(name = "destinations")
public class Destination {
    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID userId;
    @Column(nullable = false)
    private String typeLabel;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ValueType valueType;
    private BigDecimal fixedAmount;
    private BigDecimal percentage;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TargetKind targetKind;
    private String institutionCode;
    private String accountNumberEncrypted;
    private String accountHash;
    private String accountLast4;
    private String accountName;
    private UUID portfolioId;
    @Column(nullable = false)
    private int priority;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DestinationStatus status;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;
    @Version
    private Long version;

    protected Destination() {}

    public Destination(UUID userId, String typeLabel, int priority, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.typeLabel = typeLabel;
        this.priority = priority;
        this.status = DestinationStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void setValue(ValueType type, BigDecimal value) {
        this.valueType = type;
        this.fixedAmount = type == ValueType.FIXED ? value : null;
        this.percentage = type == ValueType.PERCENTAGE ? value : null;
    }

    public void targetExternal(String institutionCode, String encrypted, String hash, String last4, String accountName) {
        this.targetKind = TargetKind.EXTERNAL_ACCOUNT;
        this.institutionCode = institutionCode;
        this.accountNumberEncrypted = encrypted;
        this.accountHash = hash;
        this.accountLast4 = last4;
        this.accountName = accountName;
        this.portfolioId = null;
    }

    public void targetPortfolio(UUID portfolioId) {
        this.targetKind = TargetKind.PAYSPLIT_PORTFOLIO;
        this.portfolioId = portfolioId;
        this.institutionCode = null;
        this.accountNumberEncrypted = null;
        this.accountHash = null;
        this.accountLast4 = null;
        this.accountName = null;
    }

    public void relabel(String typeLabel) { this.typeLabel = typeLabel; }
    public void setPriority(int priority) { this.priority = priority; }
    public void setStatus(DestinationStatus status) { this.status = status; }
    public void touch(Instant now) { this.updatedAt = now; }
    public boolean isActive() { return status == DestinationStatus.ACTIVE; }

    public SplitRule toRule() {
        return new SplitRule(id.toString(), valueType, fixedAmount, percentage, isActive());
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getTypeLabel() { return typeLabel; }
    public ValueType getValueType() { return valueType; }
    public BigDecimal getFixedAmount() { return fixedAmount; }
    public BigDecimal getPercentage() { return percentage; }
    public TargetKind getTargetKind() { return targetKind; }
    public String getInstitutionCode() { return institutionCode; }
    public String getAccountNumberEncrypted() { return accountNumberEncrypted; }
    public String getAccountHash() { return accountHash; }
    public String getAccountLast4() { return accountLast4; }
    public String getAccountName() { return accountName; }
    public UUID getPortfolioId() { return portfolioId; }
    public int getPriority() { return priority; }
    public DestinationStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }
}
