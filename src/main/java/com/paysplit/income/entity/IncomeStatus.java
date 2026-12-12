package com.paysplit.income.entity;

public enum IncomeStatus {
    /** Stored and credited to spendable; allocation not decided yet (transient inside one transaction). */
    RECEIVED,
    /** An execution was created. */
    ALLOCATED,
    /** Destinations need more than the income. Nothing allocated; salary stays spendable until the user adjusts and retries. */
    ALLOCATION_BLOCKED,
    /** No active destination. Everything stays spendable; the user can add destinations and retry. */
    NO_DESTINATIONS
}
