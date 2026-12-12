package com.paysplit.payment.provider;

/** Boundary to the outside world. The only implementation in this sandbox is SimulatedPaymentProvider. */
public interface PaymentProvider {
    String name();

    ProviderResponse initiatePayment(PaymentInstruction instruction) throws ProviderTimeoutException;

    ProviderResponse reconcilePayment(String reference) throws ProviderTimeoutException;
}
