package com.paysplit.splitengine;

import java.math.BigDecimal;

/** The engine's decision for one rule. amount is 0.00 when excluded. */
public record Share(SplitRule rule, BigDecimal amount, ExclusionReason exclusion) {
    public boolean payable() {
        return exclusion == null;
    }
}
