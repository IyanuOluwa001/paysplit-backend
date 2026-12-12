package com.paysplit.payment.service;

/** Thrown out of a job so the job queue retries it with backoff (30 s, 2 min, 10 min, 30 min). */
public class TemporaryProviderFailureException extends RuntimeException {
    public TemporaryProviderFailureException(String message) {
        super(message);
    }
}
