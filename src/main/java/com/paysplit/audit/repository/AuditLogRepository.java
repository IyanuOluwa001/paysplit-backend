package com.paysplit.audit.repository;

import com.paysplit.audit.entity.AuditLog;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    Page<AuditLog> findByActorUserId(UUID actorUserId, Pageable pageable);
    List<AuditLog> findByAction(String action);
}
