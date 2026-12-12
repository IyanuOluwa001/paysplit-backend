package com.paysplit.common;

import org.springframework.http.HttpStatus;

/** A request that is well formed but breaks a business rule. Carries a stable machine-readable code. */
public class BusinessRuleException extends RuntimeException {
    private final String code;
    private final HttpStatus status;

    public BusinessRuleException(String code, String message) {
        this(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
    }

    public BusinessRuleException(HttpStatus status, String code, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public String code() { return code; }
    public HttpStatus status() { return status; }
}
