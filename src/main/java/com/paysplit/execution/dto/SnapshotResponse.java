package com.paysplit.execution.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.paysplit.destination.entity.TargetKind;
import com.paysplit.destination.service.AccountCrypto;
import com.paysplit.execution.entity.ExecutionRuleSnapshot;
import com.paysplit.splitengine.ValueType;
import java.math.BigDecimal;
import java.util.UUID;

public record SnapshotResponse(UUID destinationId, String type, ValueType valueType,
                               @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal fixedAmount,
                               @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal percentage,
                               TargetKind targetKind, String maskedAccountNumber, UUID portfolioId,
                               boolean included, String exclusionReason,
                               @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal computedAmount) {
    public static SnapshotResponse from(ExecutionRuleSnapshot s) {
        return new SnapshotResponse(s.getDestinationId(), s.getTypeLabel(), s.getValueType(), s.getFixedAmount(),
                s.getPercentage(), s.getTargetKind(), AccountCrypto.mask(s.getAccountLast4()), s.getPortfolioId(),
                s.isIncluded(), s.getExclusionReason(), s.getComputedAmount());
    }
}
