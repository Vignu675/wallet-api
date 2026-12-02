package com.example.wallet.exception;

import java.util.UUID;
import org.springframework.http.HttpStatus;

/** A debit would take the balance below zero. */
public class InsufficientFundsException extends WalletException {

    public InsufficientFundsException(UUID accountId, long balancePaise, long requestedPaise) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_FUNDS",
                "Account " + accountId + " has " + balancePaise + " paise, cannot debit " + requestedPaise);
    }
}
