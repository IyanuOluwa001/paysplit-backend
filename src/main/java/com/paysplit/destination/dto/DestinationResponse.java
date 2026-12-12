package com.paysplit.destination.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.paysplit.destination.entity.Destination;
import com.paysplit.destination.entity.DestinationStatus;
import com.paysplit.destination.entity.TargetKind;
import com.paysplit.destination.service.AccountCrypto;
import com.paysplit.splitengine.ValueType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Account numbers only ever leave the API masked (******1234). */
public record DestinationResponse(
        UUID id, String type, ValueType valueType,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal fixedAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal percentage,
        Target target, int priority, DestinationStatus status, Instant createdAt, Instant updatedAt, long version) {

    public record Target(TargetKind kind, String institutionCode, String maskedAccountNumber, String accountName,
                         UUID portfolioId) {}

    public static DestinationResponse from(Destination d) {
        return new DestinationResponse(d.getId(), d.getTypeLabel(), d.getValueType(), d.getFixedAmount(),
                d.getPercentage(),
                new Target(d.getTargetKind(), d.getInstitutionCode(), AccountCrypto.mask(d.getAccountLast4()),
                        d.getAccountName(), d.getPortfolioId()),
                d.getPriority(), d.getStatus(), d.getCreatedAt(), d.getUpdatedAt(),
                d.getVersion() == null ? 0 : d.getVersion());
    }
}
