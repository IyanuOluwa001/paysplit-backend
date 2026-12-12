package com.paysplit.audit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Append-only (a database trigger rejects UPDATE and DELETE). */
@Entity
@Table(name = "audit_logs")
public class AuditLog {
    @Id
    private UUID id;
    @Column(nullable = false)
    private Instant occurredAt;
    private UUID actorUserId;
    @Column(nullable = false)
    private String action;
    private String entityType;
    private String entityId;
    private String correlationId;
    private String details;

    protected AuditLog() {}

    public AuditLog(Instant occurredAt, UUID actorUserId, String action, String entityType, String entityId,
                    String correlationId, String details) {
        this.id = UUID.randomUUID();
        this.occurredAt = occurredAt;
        this.actorUserId = actorUserId;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.correlationId = correlationId;
        this.details = details;
    }

    public UUID getId() { return id; }
    public Instant getOccurredAt() { return occurredAt; }
    public UUID getActorUserId() { return actorUserId; }
    public String getAction() { return action; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public String getCorrelationId() { return correlationId; }
    public String getDetails() { return details; }
}
