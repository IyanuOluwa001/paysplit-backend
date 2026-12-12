package com.paysplit.ledger.entity;

import com.paysplit.common.BusinessRuleException;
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

@Entity
@Table(name = "ledger_accounts")
public class LedgerAccount {
    public static final UUID INCOME_CLEARING_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final UUID EXTERNAL_CLEARING_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Id
    private UUID id;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType type;
    private UUID userId;
    private UUID portfolioId;
    @Column(nullable = false)
    private String currency;
    /** Credits minus debits. Updated only by LedgerService while the row is locked. */
    @Column(nullable = false)
    private BigDecimal balance;
    @Column(nullable = false)
    private boolean allowNegative;
    @Column(nullable = false)
    private Instant createdAt;
    @Version
    private Long version;

    protected LedgerAccount() {}

    public LedgerAccount(AccountType type, UUID userId, UUID portfolioId, Instant now) {
        this.id = UUID.randomUUID();
        this.type = type;
        this.userId = userId;
        this.portfolioId = portfolioId;
        this.currency = "NGN";
        this.balance = BigDecimal.ZERO.setScale(2);
        this.allowNegative = false;
        this.createdAt = now;
    }

    /** Only LedgerService calls this, while holding the row lock. */
    public void apply(Direction direction, BigDecimal amount) {
        BigDecimal next = direction == Direction.CREDIT ? balance.add(amount) : balance.subtract(amount);
        if (!allowNegative && next.signum() < 0) {
            throw new BusinessRuleException("INSUFFICIENT_FUNDS",
                    "Not enough funds in " + type + " (balance " + balance + ", needed " + amount + ")");
        }
        this.balance = next;
    }

    public UUID getId() { return id; }
    public AccountType getType() { return type; }
    public UUID getUserId() { return userId; }
    public UUID getPortfolioId() { return portfolioId; }
    public String getCurrency() { return currency; }
    public BigDecimal getBalance() { return balance; }
    public boolean isAllowNegative() { return allowNegative; }
}
