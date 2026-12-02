package com.example.wallet.mapper;

import com.example.wallet.domain.Account;
import com.example.wallet.domain.LedgerEntry;
import com.example.wallet.domain.Transfer;
import com.example.wallet.dto.AccountResponse;
import com.example.wallet.dto.BalanceResponse;
import com.example.wallet.dto.LedgerEntryResponse;
import com.example.wallet.dto.TransferResponse;
import org.springframework.stereotype.Component;

/** Converts entities to response records so entities never leave the service layer. */
@Component
public class WalletMapper {

    public AccountResponse toResponse(Account account) {
        return new AccountResponse(account.getId(), account.getOwnerName(), account.getBalancePaise(),
                account.getStatus(), account.getCreatedAt(), account.getUpdatedAt());
    }

    public BalanceResponse toBalance(Account account) {
        return new BalanceResponse(account.getId(), account.getBalancePaise());
    }

    public TransferResponse toResponse(Transfer transfer) {
        return new TransferResponse(transfer.getId(), transfer.getFromAccountId(), transfer.getToAccountId(),
                transfer.getAmountPaise(), transfer.getStatus(), transfer.getCreatedAt());
    }

    public LedgerEntryResponse toResponse(LedgerEntry entry) {
        return new LedgerEntryResponse(entry.getId(), entry.getAccountId(), entry.getType(),
                entry.getAmountPaise(), entry.getBalanceAfterPaise(), entry.getTransferId(), entry.getCreatedAt());
    }
}
