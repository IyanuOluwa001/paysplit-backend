package com.paysplit.ledger.service;

import com.paysplit.ledger.entity.Direction;
import java.math.BigDecimal;
import java.util.UUID;

/** One side of a journal: debit or credit an account by a positive amount. */
public record Leg(UUID accountId, Direction direction, BigDecimal amount) {
    public static Leg debit(UUID account, BigDecimal amount) { return new Leg(account, Direction.DEBIT, amount); }
    public static Leg credit(UUID account, BigDecimal amount) { return new Leg(account, Direction.CREDIT, amount); }
}
