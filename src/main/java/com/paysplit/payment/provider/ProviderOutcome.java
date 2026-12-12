package com.paysplit.payment.provider;

public enum ProviderOutcome {
    /** Money moved. Final. */
    SUCCESS,
    /** Accepted, not final yet. Ask again later. */
    PENDING,
    /** Refused for good (e.g. closed account). Funds can be released. */
    FAILED_PERMANENT,
    /** Refused for now, nothing moved (e.g. provider busy). Safe to retry with the same reference. */
    FAILED_TEMPORARY,
    /** Status query only: the provider has no record of this reference, so it was never received. */
    NOT_FOUND
}
