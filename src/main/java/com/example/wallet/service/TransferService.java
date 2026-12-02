package com.example.wallet.service;

import com.example.wallet.dto.TransferResponse;
import java.util.UUID;

public interface TransferService {

    /**
     * Moves money between two ACTIVE accounts atomically: either both balances change and both
     * ledger entries are written, or nothing changes. The source balance can never go below zero.
     * Both account rows are locked in ascending id order, regardless of transfer direction, so two
     * opposite transfers between the same pair can never deadlock.
     *
     * @throws com.example.wallet.exception.InvalidAmountException if the amount is not within (0, max]
     * @throws com.example.wallet.exception.SameAccountTransferException if both ids are equal
     * @throws com.example.wallet.exception.AccountNotFoundException if either account does not exist
     * @throws com.example.wallet.exception.AccountNotActiveException if either account is not ACTIVE
     * @throws com.example.wallet.exception.InsufficientFundsException if the source balance is too low
     */
    TransferResponse transfer(UUID fromAccountId, UUID toAccountId, long amountPaise);

    /**
     * Returns a previously completed transfer.
     *
     * @throws com.example.wallet.exception.TransferNotFoundException if it does not exist
     */
    TransferResponse getTransfer(UUID transferId);
}
