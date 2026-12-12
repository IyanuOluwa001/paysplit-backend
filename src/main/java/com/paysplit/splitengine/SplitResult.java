package com.paysplit.splitengine;

import java.math.BigDecimal;
import java.util.List;

/**
 * Result of a split. Invariant (checked by the engine before returning):
 * income == totalAllocated + unallocated, and totalAllocated == sum of share amounts.
 * When OVER_ALLOCATED, shares is empty, totalAllocated is 0 and requested holds what the rules asked for.
 */
public record SplitResult(SplitOutcome outcome, BigDecimal income, List<Share> shares,
                          BigDecimal totalAllocated, BigDecimal unallocated, BigDecimal requested) {
}
