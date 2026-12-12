package com.paysplit.ledger.entity;

/** Every kind of money movement, with its debit and credit accounts (see docs/ledger-accounting.md). */
public enum JournalType {
    INCOME_RECEIVED,        // Dr income clearing      Cr user spendable
    PAYMENT_RESERVED,       // Dr user spendable       Cr user reserved
    PORTFOLIO_ALLOCATION,   // Dr user spendable       Cr portfolio
    PAYMENT_SETTLED,        // Dr user reserved        Cr external destination clearing
    PAYMENT_RELEASED,       // Dr user reserved        Cr user spendable   (failed or cancelled payment)
    PAYMENT_REVERSED        // Dr external clearing    Cr user spendable   (successful payment later reversed)
}
