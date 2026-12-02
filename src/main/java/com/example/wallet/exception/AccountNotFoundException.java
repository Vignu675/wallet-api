package com.example.wallet.exception;

import java.util.UUID;
import org.springframework.http.HttpStatus;

/** The referenced account does not exist. */
public class AccountNotFoundException extends WalletException {

    public AccountNotFoundException(UUID accountId) {
        super(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found: " + accountId);
    }
}
