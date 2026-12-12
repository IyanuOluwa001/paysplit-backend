package com.paysplit.ledger.entity;

public enum AccountType {
    /** System: where simulated salaries come from. Goes negative by design. */
    SIMULATED_INCOME_CLEARING,
    /** System: money that has left PaySplit to external accounts. */
    EXTERNAL_DESTINATION_CLEARING,
    /** Per user: money the user can spend. Never negative. */
    SPENDABLE,
    /** Per user: money held for payments that are not final yet. Never negative. */
    RESERVED,
    /** Per portfolio: a named pot inside PaySplit. Never negative. */
    PORTFOLIO
}
