package com.paysplit.splitengine;

public enum SplitOutcome {
    /** Shares computed; total allocated is at most the income. */
    ALLOCATED,
    /** Rules ask for more than the income. Nothing is allocated; the user must adjust destinations. */
    OVER_ALLOCATED,
    /** No active destination. Everything stays spendable. */
    NO_ACTIVE_RULES
}
