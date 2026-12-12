package com.paysplit.splitengine;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * One destination as the engine sees it. Exactly one of fixedAmount / percentage is set,
 * matching valueType. The engine never touches a database, so the caller passes plain values.
 */
public record SplitRule(String id, ValueType valueType, BigDecimal fixedAmount, BigDecimal percentage, boolean active) {
    public SplitRule {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(valueType, "valueType");
    }

    public static SplitRule fixed(String id, String amount) {
        return new SplitRule(id, ValueType.FIXED, new BigDecimal(amount), null, true);
    }

    public static SplitRule percentage(String id, String percent) {
        return new SplitRule(id, ValueType.PERCENTAGE, null, new BigDecimal(percent), true);
    }

    public SplitRule inactive() {
        return new SplitRule(id, valueType, fixedAmount, percentage, false);
    }
}
