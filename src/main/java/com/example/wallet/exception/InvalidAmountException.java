package com.example.wallet.exception;

import org.springframework.http.HttpStatus;

/** The amount is not strictly positive or exceeds the per-operation maximum. */
public class InvalidAmountException extends WalletException {

    public InvalidAmountException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_AMOUNT", message);
    }
}
