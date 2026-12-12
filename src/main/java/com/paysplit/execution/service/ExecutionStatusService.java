package com.paysplit.execution.service;

import com.paysplit.execution.entity.Allocation;
import com.paysplit.execution.entity.AllocationStatus;
import com.paysplit.execution.entity.ExecutionStatus;
import com.paysplit.execution.entity.SplitExecution;
import com.paysplit.execution.repository.AllocationRepository;
import com.paysplit.execution.repository.SplitExecutionRepository;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps allocation and execution statuses in step with payment outcomes. Has no dependency on the
 * payment module, so payments can call it without a dependency cycle.
 *
 * Execution status: PROCESSING while any allocation is open; COMPLETED when every non-skipped allocation
 * succeeded; FAILED when none did; PARTIALLY_COMPLETED for a final mix.
 */
@Service
public class ExecutionStatusService {
    private final SplitExecutionRepository executions;
    private final AllocationRepository allocations;
    private final com.paysplit.execution.repository.ExecutionRuleSnapshotRepository snapshots;
    private final Clock clock;

    public ExecutionStatusService(SplitExecutionRepository executions, AllocationRepository allocations,
                                  com.paysplit.execution.repository.ExecutionRuleSnapshotRepository snapshots, Clock clock) {
        this.executions = executions;
        this.allocations = allocations;
        this.snapshots = snapshots;
        this.clock = clock;
    }

    /** Bank details frozen in the allocation's snapshot (still encrypted). */
    public record PayoutTarget(String institutionCode, String accountNumberEncrypted, String accountName) {}

    @Transactional(readOnly = true)
    public PayoutTarget payoutTarget(UUID allocationId) {
        Allocation a = allocations.findById(allocationId).orElseThrow();
        var s = snapshots.findById(a.getSnapshotId()).orElseThrow();
        return new PayoutTarget(s.getInstitutionCode(), s.getAccountNumberEncrypted(), s.getAccountName());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void updateAllocation(UUID allocationId, AllocationStatus status, String reason) {
        Allocation a = allocations.findById(allocationId).orElseThrow();
        a.setStatus(status, reason, clock.instant());
        allocations.flush();
        recompute(a.getExecutionId());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public ExecutionStatus recompute(UUID executionId) {
        // Lock the execution so two payments finishing at once cannot compute stale statuses.
        SplitExecution e = executions.lockById(executionId).orElseThrow();
        ExecutionStatus s = derive(allocations.findByExecutionIdOrderByCreatedAt(executionId));
        e.setStatus(s, clock.instant());
        return s;
    }

    public static ExecutionStatus derive(List<Allocation> all) {
        List<AllocationStatus> considered = all.stream().map(Allocation::getStatus)
                .filter(s -> s != AllocationStatus.SKIPPED).toList();
        if (considered.isEmpty()) {
            return ExecutionStatus.COMPLETED;
        }
        if (considered.stream().anyMatch(AllocationStatus.OPEN::contains)) {
            return ExecutionStatus.PROCESSING;
        }
        long ok = considered.stream().filter(s -> s == AllocationStatus.SUCCESSFUL).count();
        if (ok == considered.size()) return ExecutionStatus.COMPLETED;
        if (ok == 0) return ExecutionStatus.FAILED;
        return ExecutionStatus.PARTIALLY_COMPLETED;
    }
}
