package com.paysplit.ledger.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.paysplit.ledger.entity.Direction;
import com.paysplit.ledger.entity.LedgerEntry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LedgerEntryResponse(UUID id, UUID transactionId, UUID accountId, String accountType, Direction direction,
                                  @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount, String currency,
                                  Instant createdAt) {
    public static LedgerEntryResponse from(LedgerEntry e, String accountType) {
        return new LedgerEntryResponse(e.getId(), e.getTransactionId(), e.getAccountId(), accountType, e.getDirection(),
                e.getAmount(), e.getCurrency(), e.getCreatedAt());
    }
}
