package com.paysplit.payment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paysplit.payment.webhook.WebhookSigner;
import org.junit.jupiter.api.Test;

class WebhookSignerTest {
    @Test
    void signatureCoversTimestampAndBody() {
        String sig = WebhookSigner.sign("secret", 1000, "{\"a\":1}");
        assertTrue(sig.startsWith("sha256="));
        assertTrue(WebhookSigner.matches(sig, WebhookSigner.sign("secret", 1000, "{\"a\":1}")));
        assertFalse(WebhookSigner.matches(sig, WebhookSigner.sign("secret", 1001, "{\"a\":1}")));
        assertFalse(WebhookSigner.matches(sig, WebhookSigner.sign("secret", 1000, "{\"a\":2}")));
        assertFalse(WebhookSigner.matches(sig, WebhookSigner.sign("other", 1000, "{\"a\":1}")));
        assertFalse(WebhookSigner.matches(sig, null));
    }
}
