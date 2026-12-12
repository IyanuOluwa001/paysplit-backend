package com.paysplit.ledger.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** A journal. Inserted by LedgerService with plain SQL; immutable afterwards (database trigger). */
@Entity
@Immutable
@Table(name = "ledger_transactions")
public class LedgerTransaction {
    @Id
    private UUID id;
    @Column(nullable = false)
    private String sourceKey;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private JournalType type;
    private UUID userId;
    private String description;
    private UUID reversesId;
    @Column(nullable = false)
    private Instant postedAt;

    protected LedgerTransaction() {}

    public UUID getId() { return id; }
    public String getSourceKey() { return sourceKey; }
    public JournalType getType() { return type; }
    public UUID getUserId() { return userId; }
    public String getDescription() { return description; }
    public UUID getReversesId() { return reversesId; }
    public Instant getPostedAt() { return postedAt; }
}
