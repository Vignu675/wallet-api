package com.example.wallet.exception;

import java.util.UUID;
import org.springframework.http.HttpStatus;

/** Source and destination of a transfer are the same account. */
public class SameAccountTransferException extends WalletException {

    public SameAccountTransferException(UUID accountId) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "SAME_ACCOUNT_TRANSFER",
                "Cannot transfer from an account to itself: " + accountId);
    }
}
