package com.paysplit.payment.dto;

import com.paysplit.payment.entity.AttemptKind;
import com.paysplit.payment.entity.PaymentAttempt;
import java.time.Instant;
import java.util.UUID;

public record PaymentAttemptResponse(UUID id, int attemptNo, AttemptKind kind, String idempotencyKey, String outcome,
                                     String providerStatus, String error, Instant startedAt, Instant finishedAt) {
    public static PaymentAttemptResponse from(PaymentAttempt a) {
        return new PaymentAttemptResponse(a.getId(), a.getAttemptNo(), a.getKind(), a.getIdempotencyKey(), a.getOutcome(),
                a.getProviderStatus(), a.getError(), a.getStartedAt(), a.getFinishedAt());
    }
}
