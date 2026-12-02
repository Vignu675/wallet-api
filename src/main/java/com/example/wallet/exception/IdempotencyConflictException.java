package com.example.wallet.exception;

import org.springframework.http.HttpStatus;

/** An Idempotency-Key was reused with a different request payload, which is always a client bug. */
public class IdempotencyConflictException extends WalletException {

    public IdempotencyConflictException(String key) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED",
                "Idempotency-Key '" + key + "' was already used with a different request payload");
    }
}
