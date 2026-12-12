package com.paysplit.ledger.service;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;

/**
 * What a client shows on its home screen.
 * totalAllocated = totalIncome - totalSpendable (it includes reserved, portfolios and money already paid out).
 */
public record BalanceSummary(
        String currency,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalIncome,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalAllocated,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalSpendable,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal reserved,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal inPortfolios,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal paidOut) {
}
