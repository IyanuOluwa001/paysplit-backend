package com.paysplit.income.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.common.BusinessRuleException;
import com.paysplit.common.NotFoundException;
import com.paysplit.destination.entity.Destination;
import com.paysplit.destination.service.DestinationService;
import com.paysplit.execution.service.ExecutionService;
import com.paysplit.income.dto.SandboxIncomeRequest;
import com.paysplit.income.entity.IncomeEvent;
import com.paysplit.income.entity.IncomeStatus;
import com.paysplit.income.repository.IncomeEventRepository;
import com.paysplit.ledger.service.LedgerService;
import com.paysplit.splitengine.InvalidSplitInputException;
import com.paysplit.splitengine.SplitEngine;
import com.paysplit.splitengine.SplitResult;
import com.paysplit.user.entity.User;
import com.paysplit.user.entity.VerificationStatus;
import com.paysplit.user.service.UserService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Receives a simulated salary and splits it, in ONE database transaction:
 * store event (idempotent) -> credit spendable -> lock user -> read destinations -> run engine ->
 * execution + allocations + portfolio journals + reservations + payment jobs.
 * If anything fails, nothing is kept. No provider is called here.
 */
@Service
public class IncomeService {
    public record Received(IncomeEvent event, boolean duplicate) {}

    private final IncomeEventRepository incomes;
    private final UserService users;
    private final DestinationService destinations;
    private final ExecutionService executions;
    private final LedgerService ledger;
    private final AuditService audit;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final SplitEngine engine = new SplitEngine();

    public IncomeService(IncomeEventRepository incomes, UserService users, DestinationService destinations,
                         ExecutionService executions, LedgerService ledger, AuditService audit, JdbcTemplate jdbc,
                         Clock clock) {
        this.incomes = incomes;
        this.users = users;
        this.destinations = destinations;
        this.executions = executions;
        this.ledger = ledger;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public Received receive(SandboxIncomeRequest req, UUID actorId) {
        User user = users.findByVirtualAccount(req.virtualAccountNumber())
                .orElseThrow(() -> new BusinessRuleException("UNKNOWN_VIRTUAL_ACCOUNT", "No user has this virtual account"));
        if (user.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new BusinessRuleException("USER_NOT_VERIFIED", "Income is only accepted for verified users");
        }
        if (req.amount().signum() <= 0 || req.amount().stripTrailingZeros().scale() > 2) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", "Amount must be positive with at most 2 decimals");
        }

        Instant now = clock.instant();
        // Idempotency enforced by the database: a concurrent duplicate waits on the unique index,
        // then inserts nothing, and we return the event the first request created.
        List<UUID> inserted = jdbc.queryForList("""
                INSERT INTO income_events (id, user_id, source, external_reference, amount, currency, status,
                                           received_at, updated_at, version)
                VALUES (?, ?, ?, ?, ?, 'NGN', 'RECEIVED', ?, ?, 0)
                ON CONFLICT (source, external_reference) DO NOTHING
                RETURNING id
                """, UUID.class, UUID.randomUUID(), user.getId(), req.source(), req.externalReference(),
                req.amount().setScale(2), Timestamp.from(now), Timestamp.from(now));
        if (inserted.isEmpty()) {
            IncomeEvent existing = incomes.findBySourceAndExternalReference(req.source(), req.externalReference()).orElseThrow();
            if (!existing.getUserId().equals(user.getId()) || existing.getAmount().compareTo(req.amount()) != 0) {
                throw new BusinessRuleException(HttpStatus.CONFLICT, "REFERENCE_REUSED",
                        "This external reference was already used for a different income");
            }
            return new Received(existing, true);
        }

        IncomeEvent event = incomes.findById(inserted.getFirst()).orElseThrow();
        ledger.recordIncome(user.getId(), event.getId(), event.getAmount());
        audit.record(actorId, AuditAction.INCOME_RECEIVED, "INCOME_EVENT", event.getId(),
                event.getAmount() + " NGN for user " + user.getId() + " ref " + event.getSource() + "/" + event.getExternalReference());
        allocate(event);
        return new Received(event, false);
    }

    /** The user retries after fixing destinations (only for ALLOCATION_BLOCKED or NO_DESTINATIONS income). */
    @Transactional
    public IncomeEvent retryAllocation(UUID userId, UUID incomeId) {
        IncomeEvent event = incomes.lockByIdAndUserId(incomeId, userId).orElseThrow(() -> new NotFoundException("Income event"));
        if (event.getStatus() != IncomeStatus.ALLOCATION_BLOCKED && event.getStatus() != IncomeStatus.NO_DESTINATIONS) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "ALREADY_ALLOCATED", "This income has already been allocated");
        }
        allocate(event);
        return event;
    }

    private void allocate(IncomeEvent event) {
        // Lock the user row: destination edits take the same lock, so this read sees one consistent
        // set of rules - never half old, half new - and rules cannot change while we split.
        users.lock(event.getUserId());
        List<Destination> all = destinations.allForExecution(event.getUserId());
        SplitResult result;
        try {
            result = engine.split(event.getAmount(), all.stream().map(Destination::toRule).toList());
        } catch (InvalidSplitInputException e) {
            block(event, e.getMessage());
            return;
        }
        Instant now = clock.instant();
        switch (result.outcome()) {
            case OVER_ALLOCATED -> block(event, "Destinations need " + result.requested() + " but the income is "
                    + result.income() + ". Nothing was allocated; adjust destinations and retry.");
            case NO_ACTIVE_RULES -> event.setStatus(IncomeStatus.NO_DESTINATIONS,
                    "No active destinations; the full amount is spendable", now);
            case ALLOCATED -> {
                executions.create(event.getId(), event.getUserId(), all, result);
                event.setStatus(IncomeStatus.ALLOCATED, null, now);
            }
        }
        incomes.flush();
    }

    private void block(IncomeEvent event, String reason) {
        event.setStatus(IncomeStatus.ALLOCATION_BLOCKED, reason, clock.instant());
        audit.record(event.getUserId(), AuditAction.INCOME_ALLOCATION_BLOCKED, "INCOME_EVENT", event.getId(), reason);
    }

    @Transactional(readOnly = true)
    public IncomeEvent get(UUID userId, UUID id) {
        return incomes.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Income event"));
    }

    @Transactional(readOnly = true)
    public Page<IncomeEvent> list(UUID userId, Pageable pageable) {
        return incomes.findByUserId(userId, pageable);
    }
}
