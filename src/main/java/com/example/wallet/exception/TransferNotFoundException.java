package com.example.wallet.exception;

import java.util.UUID;
import org.springframework.http.HttpStatus;

/** The referenced transfer does not exist. */
public class TransferNotFoundException extends WalletException {

    public TransferNotFoundException(UUID transferId) {
        super(HttpStatus.NOT_FOUND, "TRANSFER_NOT_FOUND", "Transfer not found: " + transferId);
    }
}
