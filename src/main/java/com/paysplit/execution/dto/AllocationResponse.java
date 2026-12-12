package com.paysplit.execution.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.paysplit.destination.entity.TargetKind;
import com.paysplit.execution.entity.AllocationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AllocationResponse(UUID id, UUID destinationId, String destinationType, TargetKind targetKind,
                                 String maskedAccountNumber, UUID portfolioId,
                                 @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount, String currency,
                                 AllocationStatus status, String statusReason, UUID paymentId, Instant updatedAt) {
}
