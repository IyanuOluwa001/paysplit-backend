package com.paysplit.payment.provider;

/**
 * Timeout, connection reset or 5xx: we do NOT know whether the transfer happened.
 * The payment becomes UNKNOWN and is resolved by asking the provider, never by blindly re-sending.
 */
public class ProviderTimeoutException extends Exception {
    public ProviderTimeoutException(String message) {
        super(message);
    }
}
