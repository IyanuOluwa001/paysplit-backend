package com.paysplit.audit.dto;

import com.paysplit.audit.entity.AuditLog;
import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(UUID id, Instant occurredAt, UUID actorUserId, String action, String entityType,
                               String entityId, String correlationId, String details) {
    public static AuditLogResponse from(AuditLog a) {
        return new AuditLogResponse(a.getId(), a.getOccurredAt(), a.getActorUserId(), a.getAction(),
                a.getEntityType(), a.getEntityId(), a.getCorrelationId(), a.getDetails());
    }
}
