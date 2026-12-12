package com.paysplit.income.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The simulated-income endpoint only works when SANDBOX_ENABLED=true. */
@ConfigurationProperties("paysplit.sandbox")
public record SandboxProperties(boolean enabled) {
}
