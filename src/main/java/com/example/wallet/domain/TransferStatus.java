package com.example.wallet.domain;

/** Transfers are atomic, so a stored transfer is always COMPLETED; refusals leave no row. */
public enum TransferStatus {
    COMPLETED
}
