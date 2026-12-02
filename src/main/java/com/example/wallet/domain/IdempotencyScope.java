package com.example.wallet.domain;

/** The operation an idempotency key was used for. The same key may be reused across scopes. */
public enum IdempotencyScope {
    CREATE_ACCOUNT,
    DEPOSIT,
    WITHDRAWAL,
    TRANSFER
}
