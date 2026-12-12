package com.paysplit.execution.service;

import com.paysplit.common.NotFoundException;
import com.paysplit.destination.service.AccountCrypto;
import com.paysplit.execution.dto.AllocationResponse;
import com.paysplit.execution.dto.ExecutionResponse;
import com.paysplit.execution.dto.SnapshotResponse;
import com.paysplit.execution.entity.Allocation;
import com.paysplit.execution.entity.ExecutionRuleSnapshot;
import com.paysplit.execution.entity.SplitExecution;
import com.paysplit.execution.repository.AllocationRepository;
import com.paysplit.execution.repository.ExecutionRuleSnapshotRepository;
import com.paysplit.execution.repository.SplitExecutionRepository;
import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.repository.PaymentRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ExecutionQueryService {
    private final SplitExecutionRepository executions;
    private final AllocationRepository allocations;
    private final ExecutionRuleSnapshotRepository snapshots;
    private final PaymentRepository payments;

    public ExecutionQueryService(SplitExecutionRepository executions, AllocationRepository allocations,
                                 ExecutionRuleSnapshotRepository snapshots, PaymentRepository payments) {
        this.executions = executions;
        this.allocations = allocations;
        this.snapshots = snapshots;
        this.payments = payments;
    }

    public Page<ExecutionResponse> list(UUID userId, Pageable pageable) {
        return executions.findByUserId(userId, pageable).map(e -> summary(e, null, null));
    }

    public ExecutionResponse detail(UUID userId, UUID id) {
        SplitExecution e = owned(userId, id);
        return summary(e, allocationsOf(e), snapshots.findByExecutionIdOrderByPriorityAscCreatedAtAsc(id).stream()
                .map(SnapshotResponse::from).toList());
    }

    public List<AllocationResponse> allocations(UUID userId, UUID id) {
        return allocationsOf(owned(userId, id));
    }

    public Optional<UUID> executionIdForIncome(UUID incomeEventId) {
        return executions.findByIncomeEventId(incomeEventId).map(SplitExecution::getId);
    }

    private SplitExecution owned(UUID userId, UUID id) {
        return executions.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Execution"));
    }

    private List<AllocationResponse> allocationsOf(SplitExecution e) {
        Map<UUID, ExecutionRuleSnapshot> snaps = snapshots.findByExecutionIdOrderByPriorityAscCreatedAtAsc(e.getId())
                .stream().collect(Collectors.toMap(ExecutionRuleSnapshot::getId, Function.identity()));
        Map<UUID, UUID> paymentByAllocation = payments.findByExecutionId(e.getId()).stream()
                .collect(Collectors.toMap(Payment::getAllocationId, Payment::getId));
        return allocations.findByExecutionIdOrderByCreatedAt(e.getId()).stream().map(a -> {
            ExecutionRuleSnapshot s = snaps.get(a.getSnapshotId());
            return toResponse(a, s, paymentByAllocation.get(a.getId()));
        }).toList();
    }

    private static AllocationResponse toResponse(Allocation a, ExecutionRuleSnapshot s, UUID paymentId) {
        return new AllocationResponse(a.getId(), a.getDestinationId(), s.getTypeLabel(), a.getTargetKind(),
                AccountCrypto.mask(s.getAccountLast4()), a.getPortfolioId(), a.getAmount(), a.getCurrency(),
                a.getStatus(), a.getStatusReason(), paymentId, a.getUpdatedAt());
    }

    private static ExecutionResponse summary(SplitExecution e, List<AllocationResponse> allocs, List<SnapshotResponse> snaps) {
        return new ExecutionResponse(e.getId(), e.getIncomeEventId(), e.getStatus(), e.getIncomeAmount(),
                e.getTotalAllocated(), e.getUnallocated(), e.getCreatedAt(), e.getUpdatedAt(), allocs, snaps);
    }
}
