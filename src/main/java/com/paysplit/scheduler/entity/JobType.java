package com.paysplit.scheduler.entity;

public enum JobType {
    /** Send (or re-send with the same reference) a payment to the provider. */
    PAYMENT_SUBMIT,
    /** Ask the provider what happened to a PENDING or UNKNOWN payment. Never re-sends blindly. */
    PAYMENT_RECONCILE,
    /** Apply a stored provider webhook. */
    WEBHOOK_PROCESS
}
