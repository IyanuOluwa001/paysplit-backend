package com.paysplit.payment.provider;

import java.math.BigDecimal;

/** What we ask the provider to do. reference is the idempotency key: same reference, same transfer. */
public record PaymentInstruction(String reference, BigDecimal amount, String currency, String institutionCode,
                                 String accountNumber, String accountName) {
    @Override
    public String toString() {
        String last4 = accountNumber == null ? "" : accountNumber.substring(Math.max(0, accountNumber.length() - 4));
        return "PaymentInstruction[reference=" + reference + ", amount=" + amount + ", account=******" + last4 + "]";
    }
}
