package com.paysplit.payment.provider;

public record ProviderResponse(ProviderOutcome outcome, String providerStatus, String message) {
}
