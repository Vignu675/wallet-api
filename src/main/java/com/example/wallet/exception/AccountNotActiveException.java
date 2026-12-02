package com.example.wallet.exception;

import java.util.UUID;
import org.springframework.http.HttpStatus;

/** The account exists but is not ACTIVE, so it cannot move money. */
public class AccountNotActiveException extends WalletException {

    public AccountNotActiveException(UUID accountId) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "ACCOUNT_NOT_ACTIVE", "Account is not active: " + accountId);
    }
}
