package com.paysplit.payment.entity;

import java.util.EnumSet;
import java.util.Set;

public enum PaymentStatus {
    CREATED, PENDING, PROCESSING, SUCCESSFUL, FAILED, UNKNOWN, REVERSED;

    /** Final states never move backwards (late or out-of-order provider events are ignored). REVERSED only follows SUCCESSFUL. */
    public static final Set<PaymentStatus> FINAL = EnumSet.of(SUCCESSFUL, FAILED, REVERSED);

    public boolean isFinal() {
        return FINAL.contains(this);
    }
}
