package com.example.wallet.exception;

import org.springframework.http.HttpStatus;

/** The operation moves money, so the Idempotency-Key header is mandatory. */
public class IdempotencyKeyRequiredException extends WalletException {

    public IdempotencyKeyRequiredException() {
        super(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_REQUIRED",
                "The Idempotency-Key header is required for this operation");
    }
}
