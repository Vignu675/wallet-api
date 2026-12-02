package com.example.wallet.service;

import com.example.wallet.dto.AccountResponse;
import com.example.wallet.dto.BalanceResponse;
import com.example.wallet.dto.LedgerEntryResponse;
import com.example.wallet.dto.PageResponse;
import java.util.UUID;

public interface AccountService {

    /** Opens a new ACTIVE account with a zero balance. */
    AccountResponse createAccount(String ownerName);

    /**
     * Returns the account details.
     *
     * @throws com.example.wallet.exception.AccountNotFoundException if it does not exist
     */
    AccountResponse getAccount(UUID accountId);

    /**
     * Returns only the balance of the account.
     *
     * @throws com.example.wallet.exception.AccountNotFoundException if it does not exist
     */
    BalanceResponse getBalance(UUID accountId);

    /**
     * Adds money to an ACTIVE account and records a DEPOSIT ledger entry in the same transaction.
     * The account row is locked so concurrent deposits cannot lose an update.
     *
     * @throws com.example.wallet.exception.InvalidAmountException if the amount is not within (0, max]
     * @throws com.example.wallet.exception.AccountNotFoundException if the account does not exist
     * @throws com.example.wallet.exception.AccountNotActiveException if the account is not ACTIVE
     */
    LedgerEntryResponse deposit(UUID accountId, long amountPaise);

    /**
     * Removes money from an ACTIVE account and records a WITHDRAWAL ledger entry in the same
     * transaction. The balance can never go below zero: a withdrawal larger than the balance is refused
     * and changes nothing.
     *
     * @throws com.example.wallet.exception.InvalidAmountException if the amount is not within (0, max]
     * @throws com.example.wallet.exception.AccountNotFoundException if the account does not exist
     * @throws com.example.wallet.exception.AccountNotActiveException if the account is not ACTIVE
     * @throws com.example.wallet.exception.InsufficientFundsException if the balance is smaller than the amount
     */
    LedgerEntryResponse withdraw(UUID accountId, long amountPaise);

    /**
     * Returns one page of the account's ledger, newest entry first.
     *
     * @param page zero-based page index
     * @param size entries per page
     * @throws com.example.wallet.exception.AccountNotFoundException if the account does not exist
     */
    PageResponse<LedgerEntryResponse> getTransactions(UUID accountId, int page, int size);
}
