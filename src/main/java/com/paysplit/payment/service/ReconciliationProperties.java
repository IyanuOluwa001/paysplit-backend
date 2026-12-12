package com.paysplit.payment.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("paysplit.reconciliation")
public record ReconciliationProperties(boolean enabled, long intervalMs, Duration overdueAfter, String ledgerCheckCron) {
}
