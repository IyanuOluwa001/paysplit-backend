package com.paysplit.payment.webhook;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("paysplit.webhook")
public record WebhookProperties(String secret, Duration tolerance) {
}
