package com.paysplit.common;

/** Resource does not exist, or belongs to someone else. Both return 404 so ids cannot be probed. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String what) {
        super(what + " not found");
    }
}
