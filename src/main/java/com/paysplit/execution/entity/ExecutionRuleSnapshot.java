package com.paysplit.execution.entity;

import com.paysplit.destination.entity.Destination;
import com.paysplit.destination.entity.TargetKind;
import com.paysplit.splitengine.ValueType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Frozen copy of a destination as it was when the split ran. Editing or deactivating the destination
 * later never changes this row (a database trigger rejects UPDATE and DELETE).
 */
@Entity
@Immutable
@Table(name = "execution_rule_snapshots")
public class ExecutionRuleSnapshot {
    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID executionId;
    @Column(nullable = false)
    private UUID destinationId;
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
    private UUID portfolioId;
    private String institutionCode;
    private String accountNumberEncrypted;
    private String accountLast4;
    private String accountName;
    private int priority;
    private boolean included;
    private String exclusionReason;
    @Column(nullable = false)
    private BigDecimal computedAmount;
    @Column(nullable = false)
    private Instant createdAt;

    protected ExecutionRuleSnapshot() {}

    public ExecutionRuleSnapshot(UUID executionId, Destination d, boolean included, String exclusionReason,
                                 BigDecimal computedAmount, Instant now) {
        this.id = UUID.randomUUID();
        this.executionId = executionId;
        this.destinationId = d.getId();
        this.typeLabel = d.getTypeLabel();
        this.valueType = d.getValueType();
        this.fixedAmount = d.getFixedAmount();
        this.percentage = d.getPercentage();
        this.targetKind = d.getTargetKind();
        this.portfolioId = d.getPortfolioId();
        this.institutionCode = d.getInstitutionCode();
        this.accountNumberEncrypted = d.getAccountNumberEncrypted();
        this.accountLast4 = d.getAccountLast4();
        this.accountName = d.getAccountName();
        this.priority = d.getPriority();
        this.included = included;
        this.exclusionReason = exclusionReason;
        this.computedAmount = computedAmount;
        this.createdAt = now;
    }

    public UUID getId() { return id; }
    public UUID getExecutionId() { return executionId; }
    public UUID getDestinationId() { return destinationId; }
    public String getTypeLabel() { return typeLabel; }
    public ValueType getValueType() { return valueType; }
    public BigDecimal getFixedAmount() { return fixedAmount; }
    public BigDecimal getPercentage() { return percentage; }
    public TargetKind getTargetKind() { return targetKind; }
    public UUID getPortfolioId() { return portfolioId; }
    public String getInstitutionCode() { return institutionCode; }
    public String getAccountNumberEncrypted() { return accountNumberEncrypted; }
    public String getAccountLast4() { return accountLast4; }
    public String getAccountName() { return accountName; }
    public int getPriority() { return priority; }
    public boolean isIncluded() { return included; }
    public String getExclusionReason() { return exclusionReason; }
    public BigDecimal getComputedAmount() { return computedAmount; }
    public Instant getCreatedAt() { return createdAt; }
}
