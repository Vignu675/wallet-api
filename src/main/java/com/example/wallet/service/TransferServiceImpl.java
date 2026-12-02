package com.example.wallet.service;

import com.example.wallet.domain.Account;
import com.example.wallet.domain.LedgerEntry;
import com.example.wallet.domain.LedgerEntryType;
import com.example.wallet.domain.Money;
import com.example.wallet.domain.Transfer;
import com.example.wallet.dto.TransferResponse;
import com.example.wallet.exception.AccountNotActiveException;
import com.example.wallet.exception.AccountNotFoundException;
import com.example.wallet.exception.SameAccountTransferException;
import com.example.wallet.exception.TransferNotFoundException;
import com.example.wallet.mapper.WalletMapper;
import com.example.wallet.repository.AccountRepository;
import com.example.wallet.repository.LedgerEntryRepository;
import com.example.wallet.repository.TransferRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferServiceImpl implements TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferServiceImpl.class);

    private final AccountRepository accounts;
    private final TransferRepository transfers;
    private final LedgerEntryRepository ledger;
    private final WalletMapper mapper;
    private final Clock clock;

    public TransferServiceImpl(AccountRepository accounts, TransferRepository transfers,
                               LedgerEntryRepository ledger, WalletMapper mapper, Clock clock) {
        this.accounts = accounts;
        this.transfers = transfers;
        this.ledger = ledger;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public TransferResponse transfer(UUID fromAccountId, UUID toAccountId, long amountPaise) {
        Money.requireValidAmount(amountPaise);
        if (fromAccountId.equals(toAccountId)) {
            throw new SameAccountTransferException(fromAccountId);
        }

        // Lock in a fixed global order (ascending id) so opposite transfers cannot deadlock.
        boolean fromFirst = fromAccountId.compareTo(toAccountId) < 0;
        Account first = lockActive(fromFirst ? fromAccountId : toAccountId);
        Account second = lockActive(fromFirst ? toAccountId : fromAccountId);
        Account from = fromFirst ? first : second;
        Account to = fromFirst ? second : first;

        Instant now = Instant.now(clock);
        from.debit(amountPaise, now);   // throws before anything is written if funds are short
        to.credit(amountPaise, now);

        Transfer transfer = transfers.save(new Transfer(fromAccountId, toAccountId, amountPaise, now));
        ledger.save(new LedgerEntry(fromAccountId, LedgerEntryType.TRANSFER_DEBIT,
                amountPaise, from.getBalancePaise(), transfer.getId(), now));
        ledger.save(new LedgerEntry(toAccountId, LedgerEntryType.TRANSFER_CREDIT,
                amountPaise, to.getBalancePaise(), transfer.getId(), now));

        log.info("Transfer {} applied in transaction (becomes final on commit): {} paise from {} to {}", transfer.getId(), amountPaise,
                fromAccountId, toAccountId);
        return mapper.toResponse(transfer);
    }

    @Override
    @Transactional(readOnly = true)
    public TransferResponse getTransfer(UUID transferId) {
        return transfers.findById(transferId)
                .map(mapper::toResponse)
                .orElseThrow(() -> new TransferNotFoundException(transferId));
    }

    private Account lockActive(UUID accountId) {
        Account account = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
        if (!account.isActive()) {
            throw new AccountNotActiveException(accountId);
        }
        return account;
    }
}
