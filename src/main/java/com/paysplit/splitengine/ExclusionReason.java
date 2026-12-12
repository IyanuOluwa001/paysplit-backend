package com.paysplit.splitengine;

public enum ExclusionReason {
    /** Destination was inactive when the split ran. */
    INACTIVE,
    /** The computed amount rounded to zero (e.g. 0.0001% of a small income). Recorded, never paid. */
    ZERO_AMOUNT
}
