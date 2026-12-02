package com.example.wallet.exception;

import org.springframework.http.HttpStatus;

/** Base type for every expected, business-level failure. Carries the HTTP status and a stable error code. */
public abstract class WalletException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected WalletException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    /** Stable, machine-readable identifier clients can switch on (the message text may change). */
    public String getCode() {
        return code;
    }
}
