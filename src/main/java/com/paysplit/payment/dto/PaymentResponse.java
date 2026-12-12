package com.paysplit.payment.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(UUID id, UUID allocationId, UUID executionId, UUID destinationId,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount, String currency,
                              PaymentStatus status, String idempotencyKey, int generation, int attemptCount,
                              String failureCode, String failureReason, boolean manualReview,
                              Instant createdAt, Instant updatedAt, Instant completedAt) {
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getAllocationId(), p.getExecutionId(), p.getDestinationId(), p.getAmount(),
                p.getCurrency(), p.getStatus(), p.getIdempotencyKey(), p.getGeneration(), p.getAttemptCount(),
                p.getFailureCode(), p.getFailureReason(), p.isManualReview(), p.getCreatedAt(), p.getUpdatedAt(),
                p.getCompletedAt());
    }
}
