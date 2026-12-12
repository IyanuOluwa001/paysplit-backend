package com.paysplit.audit.controller;

import com.paysplit.audit.dto.AuditLogResponse;
import com.paysplit.audit.repository.AuditLogRepository;
import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.config.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Audit")
@RequestMapping("/api/v1")
public class AuditController {
    private final AuditLogRepository repository;

    public AuditController(AuditLogRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "My audit trail", description = "Actions performed by the authenticated user, newest first.")
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> mine(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(repository.findByActorUserId(CurrentUser.id(),
                Paging.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt"))), AuditLogResponse::from);
    }

    @GetMapping("/admin/audit-logs")
    @Operation(summary = "All audit entries (ADMIN)")
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> all(@RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(repository.findAll(Paging.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt"))),
                AuditLogResponse::from);
    }
}
