package com.paysplit.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** NGN money helpers. Money is always BigDecimal with scale 2, compared with compareTo. */
public final class Money {
    public static final String CURRENCY = "NGN";
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

    private Money() {}

    public static BigDecimal of(String value) {
        return new BigDecimal(value).setScale(2, RoundingMode.UNNECESSARY);
    }

    public static boolean isPositive(BigDecimal v) {
        return v != null && v.compareTo(BigDecimal.ZERO) > 0;
    }
}
