package com.paysplit.common;

public class TooManyRequestsException extends RuntimeException {
    public TooManyRequestsException() {
        super("Too many requests, try again later");
    }
}
