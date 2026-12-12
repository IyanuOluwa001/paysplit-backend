package com.paysplit.income.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.paysplit.income.entity.IncomeEvent;
import com.paysplit.income.entity.IncomeStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record IncomeEventResponse(UUID id, UUID userId, String source, String externalReference,
                                  @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount, String currency,
                                  IncomeStatus status, String statusReason, UUID executionId, Instant receivedAt) {
    public static IncomeEventResponse from(IncomeEvent e, UUID executionId) {
        return new IncomeEventResponse(e.getId(), e.getUserId(), e.getSource(), e.getExternalReference(), e.getAmount(),
                e.getCurrency(), e.getStatus(), e.getStatusReason(), executionId, e.getReceivedAt());
    }
}
