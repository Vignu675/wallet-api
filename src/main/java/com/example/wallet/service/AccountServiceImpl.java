package com.example.wallet.service;

import com.example.wallet.domain.Account;
import com.example.wallet.domain.LedgerEntry;
import com.example.wallet.domain.LedgerEntryType;
import com.example.wallet.domain.Money;
import com.example.wallet.dto.AccountResponse;
import com.example.wallet.dto.BalanceResponse;
import com.example.wallet.dto.LedgerEntryResponse;
import com.example.wallet.exception.AccountNotActiveException;
import com.example.wallet.exception.AccountNotFoundException;
import com.example.wallet.mapper.WalletMapper;
import com.example.wallet.repository.AccountRepository;
import com.example.wallet.repository.LedgerEntryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountServiceImpl implements AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountServiceImpl.class);

    private final AccountRepository accounts;
    private final LedgerEntryRepository ledger;
    private final WalletMapper mapper;
    private final Clock clock;

    public AccountServiceImpl(AccountRepository accounts, LedgerEntryRepository ledger,
                              WalletMapper mapper, Clock clock) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public AccountResponse createAccount(String ownerName) {
        Account account = accounts.save(new Account(ownerName.strip(), Instant.now(clock)));
        log.info("Created account {}", account.getId());
        return mapper.toResponse(account);
    }

    @Override
    @Transactional(readOnly = true)
    public AccountResponse getAccount(UUID accountId) {
        return mapper.toResponse(find(accountId));
    }

    @Override
    @Transactional(readOnly = true)
    public BalanceResponse getBalance(UUID accountId) {
        return mapper.toBalance(find(accountId));
    }

    @Override
    @Transactional
    public LedgerEntryResponse deposit(UUID accountId, long amountPaise) {
        Money.requireValidAmount(amountPaise);
        Account account = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
        if (!account.isActive()) {
            throw new AccountNotActiveException(accountId);
        }
        Instant now = Instant.now(clock);
        account.credit(amountPaise, now);
        LedgerEntry entry = ledger.save(new LedgerEntry(accountId, LedgerEntryType.DEPOSIT,
                amountPaise, account.getBalancePaise(), null, now));
        log.info("Deposited {} paise into account {}", amountPaise, accountId);
        return mapper.toResponse(entry);
    }

    private Account find(UUID accountId) {
        return accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
    }
}
