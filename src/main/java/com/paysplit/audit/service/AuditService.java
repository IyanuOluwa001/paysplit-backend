package com.paysplit.audit.service;

import com.paysplit.audit.entity.AuditLog;
import com.paysplit.audit.repository.AuditLogRepository;
import com.paysplit.common.CorrelationIdFilter;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records who did what. Joins the caller's transaction, so an audit row exists exactly when
 * the business change it describes was committed. details must never hold secrets or full account numbers.
 */
@Service
public class AuditService {
    private final AuditLogRepository repository;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void record(UUID actor, AuditAction action, String entityType, Object entityId, String details) {
        repository.save(new AuditLog(clock.instant(), actor, action.name(), entityType,
                entityId == null ? null : entityId.toString(), CorrelationIdFilter.current(), details));
    }

    /** For events that must be kept even when the surrounding work fails (e.g. a failed login). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordIndependently(UUID actor, AuditAction action, String entityType, Object entityId, String details) {
        record(actor, action, entityType, entityId, details);
    }
}
