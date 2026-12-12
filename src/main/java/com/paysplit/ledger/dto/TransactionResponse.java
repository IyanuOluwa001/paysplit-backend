package com.paysplit.ledger.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.paysplit.ledger.entity.JournalType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One money movement in the user's history: a ledger journal, with its entries and,
 * when it belongs to a payment or allocation, the related id (sourceKey).
 */
public record TransactionResponse(UUID id, JournalType type, String description, String sourceKey,
                                  @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount, String currency,
                                  UUID reversesId, Instant postedAt, List<LedgerEntryResponse> entries) {
}
