package com.paysplit.payment.webhook;

/** type is PAYMENT_SUCCEEDED, PAYMENT_FAILED or PAYMENT_REVERSED. */
public record WebhookPayload(String eventId, String type, String reference, String reason) {
}
