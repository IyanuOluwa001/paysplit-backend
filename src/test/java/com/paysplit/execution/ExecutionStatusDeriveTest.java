package com.paysplit.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paysplit.destination.entity.Destination;
import com.paysplit.execution.entity.Allocation;
import com.paysplit.execution.entity.AllocationStatus;
import com.paysplit.execution.entity.ExecutionRuleSnapshot;
import com.paysplit.execution.entity.ExecutionStatus;
import com.paysplit.execution.service.ExecutionStatusService;
import com.paysplit.splitengine.ValueType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExecutionStatusDeriveTest {
    private static List<Allocation> of(AllocationStatus... statuses) {
        Destination d = new Destination(UUID.randomUUID(), "x", 1, Instant.now());
        d.setValue(ValueType.FIXED, BigDecimal.TEN);
        d.targetPortfolio(UUID.randomUUID());
        return Arrays.stream(statuses).map(s -> new Allocation(UUID.randomUUID(), UUID.randomUUID(),
                new ExecutionRuleSnapshot(UUID.randomUUID(), d, true, null, BigDecimal.TEN, Instant.now()),
                BigDecimal.TEN, s, null, Instant.now())).toList();
    }

    @Test
    void derivesExecutionStatus() {
        assertEquals(ExecutionStatus.COMPLETED, ExecutionStatusService.derive(of()));
        assertEquals(ExecutionStatus.COMPLETED, ExecutionStatusService.derive(of(AllocationStatus.SKIPPED)));
        assertEquals(ExecutionStatus.COMPLETED, ExecutionStatusService.derive(of(AllocationStatus.SUCCESSFUL, AllocationStatus.SKIPPED)));
        assertEquals(ExecutionStatus.PROCESSING, ExecutionStatusService.derive(of(AllocationStatus.SUCCESSFUL, AllocationStatus.UNKNOWN)));
        assertEquals(ExecutionStatus.PROCESSING, ExecutionStatusService.derive(of(AllocationStatus.FAILED, AllocationStatus.PENDING)));
        assertEquals(ExecutionStatus.PARTIALLY_COMPLETED, ExecutionStatusService.derive(of(AllocationStatus.SUCCESSFUL, AllocationStatus.FAILED)));
        assertEquals(ExecutionStatus.FAILED, ExecutionStatusService.derive(of(AllocationStatus.FAILED, AllocationStatus.REVERSED)));
    }
}
