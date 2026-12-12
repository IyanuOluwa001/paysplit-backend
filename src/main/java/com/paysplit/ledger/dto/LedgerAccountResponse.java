package com.paysplit.ledger.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.paysplit.ledger.entity.AccountType;
import com.paysplit.ledger.entity.LedgerAccount;
import java.math.BigDecimal;
import java.util.UUID;

public record LedgerAccountResponse(UUID id, AccountType type, UUID portfolioId, String currency,
                                    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balance) {
    public static LedgerAccountResponse from(LedgerAccount a) {
        return new LedgerAccountResponse(a.getId(), a.getType(), a.getPortfolioId(), a.getCurrency(), a.getBalance());
    }
}
