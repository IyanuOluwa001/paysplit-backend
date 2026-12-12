package com.paysplit.execution.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.destination.entity.Destination;
import com.paysplit.destination.entity.TargetKind;
import com.paysplit.execution.entity.Allocation;
import com.paysplit.execution.entity.AllocationStatus;
import com.paysplit.execution.entity.ExecutionRuleSnapshot;
import com.paysplit.execution.entity.SplitExecution;
import com.paysplit.execution.repository.AllocationRepository;
import com.paysplit.execution.repository.ExecutionRuleSnapshotRepository;
import com.paysplit.execution.repository.SplitExecutionRepository;
import com.paysplit.ledger.service.LedgerService;
import com.paysplit.payment.service.PaymentCreator;
import com.paysplit.splitengine.ExclusionReason;
import com.paysplit.splitengine.Share;
import com.paysplit.splitengine.SplitResult;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns an engine result into durable records, in the income transaction:
 * one execution, a frozen snapshot per destination considered, and an allocation per active share.
 * Portfolio shares complete immediately (one journal); external shares reserve funds and get a payment job.
 */
@Service
public class ExecutionService {
    private final SplitExecutionRepository executions;
    private final ExecutionRuleSnapshotRepository snapshots;
    private final AllocationRepository allocations;
    private final ExecutionStatusService statuses;
    private final LedgerService ledger;
    private final PaymentCreator paymentCreator;
    private final AuditService audit;
    private final Clock clock;

    public ExecutionService(SplitExecutionRepository executions, ExecutionRuleSnapshotRepository snapshots,
                            AllocationRepository allocations, ExecutionStatusService statuses, LedgerService ledger,
                            PaymentCreator paymentCreator, AuditService audit, Clock clock) {
        this.executions = executions;
        this.snapshots = snapshots;
        this.allocations = allocations;
        this.statuses = statuses;
        this.ledger = ledger;
        this.paymentCreator = paymentCreator;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public SplitExecution create(UUID incomeEventId, UUID userId, List<Destination> destinations, SplitResult result) {
        Instant now = clock.instant();
        Map<String, Destination> byId = destinations.stream()
                .collect(Collectors.toMap(d -> d.getId().toString(), Function.identity()));
        // unique(income_event_id) guarantees one execution per income even if this is ever called twice
        SplitExecution exec = executions.saveAndFlush(new SplitExecution(incomeEventId, userId, result.income(),
                result.totalAllocated(), result.unallocated(), now));

        BigDecimal allocationSum = BigDecimal.ZERO;
        for (Share share : result.shares()) {
            Destination d = byId.get(share.rule().id());
            ExecutionRuleSnapshot snap = snapshots.saveAndFlush(new ExecutionRuleSnapshot(exec.getId(), d,
                    share.payable(), share.exclusion() == null ? null : share.exclusion().name(), share.amount(), now));
            if (share.exclusion() == ExclusionReason.INACTIVE) {
                continue; // recorded in the snapshot only
            }
            if (share.exclusion() == ExclusionReason.ZERO_AMOUNT) {
                allocations.saveAndFlush(new Allocation(exec.getId(), userId, snap, share.amount(),
                        AllocationStatus.SKIPPED, "Amount rounds to zero", now));
                continue;
            }
            allocationSum = allocationSum.add(share.amount());
            if (d.getTargetKind() == TargetKind.PAYSPLIT_PORTFOLIO) {
                Allocation a = allocations.saveAndFlush(new Allocation(exec.getId(), userId, snap, share.amount(),
                        AllocationStatus.SUCCESSFUL, null, now));
                ledger.allocateToPortfolio(userId, a.getId(), d.getPortfolioId(), share.amount());
            } else {
                Allocation a = allocations.saveAndFlush(new Allocation(exec.getId(), userId, snap, share.amount(),
                        AllocationStatus.PENDING, null, now));
                paymentCreator.create(a.getId(), exec.getId(), userId, d.getId(), share.amount());
            }
        }
        // invariant: allocation rows sum to the execution total
        if (allocationSum.compareTo(exec.getTotalAllocated()) != 0) {
            throw new IllegalStateException("Allocations " + allocationSum + " != execution total " + exec.getTotalAllocated());
        }
        statuses.recompute(exec.getId());
        audit.record(userId, AuditAction.EXECUTION_CREATED, "EXECUTION", exec.getId(),
                "income=" + exec.getIncomeAmount() + " allocated=" + exec.getTotalAllocated()
                        + " unallocated=" + exec.getUnallocated());
        return exec;
    }
}
