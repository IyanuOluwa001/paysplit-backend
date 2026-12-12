package com.paysplit.execution.entity;

import java.util.EnumSet;
import java.util.Set;

public enum AllocationStatus {
    CREATED, PENDING, PROCESSING, SUCCESSFUL, FAILED, UNKNOWN, REVERSED, SKIPPED;

    /** Still waiting for a final outcome. */
    public static final Set<AllocationStatus> OPEN = EnumSet.of(CREATED, PENDING, PROCESSING, UNKNOWN);
}
