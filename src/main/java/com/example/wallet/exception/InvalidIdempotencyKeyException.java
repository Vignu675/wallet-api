package com.example.wallet.exception;

import org.springframework.http.HttpStatus;

/** The Idempotency-Key header is present but blank or too long. */
public class InvalidIdempotencyKeyException extends WalletException {

    public InvalidIdempotencyKeyException(int maxLength) {
        super(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_INVALID",
                "Idempotency-Key must be 1 to " + maxLength + " visible characters");
    }
}
