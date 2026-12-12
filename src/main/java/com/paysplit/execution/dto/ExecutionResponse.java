package com.paysplit.execution.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.paysplit.execution.entity.ExecutionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExecutionResponse(UUID id, UUID incomeEventId, ExecutionStatus status,
                                @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal incomeAmount,
                                @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalAllocated,
                                @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal unallocated,
                                Instant createdAt, Instant updatedAt,
                                List<AllocationResponse> allocations, List<SnapshotResponse> ruleSnapshots) {
}
