package com.example.wallet.service;

import com.example.wallet.domain.Account;
import com.example.wallet.domain.LedgerEntry;
import com.example.wallet.domain.LedgerEntryType;
import com.example.wallet.domain.Money;
import com.example.wallet.dto.AccountResponse;
import com.example.wallet.dto.BalanceResponse;
import com.example.wallet.dto.LedgerEntryResponse;
import com.example.wallet.dto.PageResponse;
import com.example.wallet.exception.AccountNotActiveException;
import com.example.wallet.exception.AccountNotFoundException;
import com.example.wallet.mapper.WalletMapper;
import com.example.wallet.repository.AccountRepository;
import com.example.wallet.repository.LedgerEntryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
        Account account = lockActive(accountId);
        Instant now = Instant.now(clock);
        account.credit(amountPaise, now);
        LedgerEntry entry = ledger.save(new LedgerEntry(accountId, LedgerEntryType.DEPOSIT,
                amountPaise, account.getBalancePaise(), null, now));
        log.info("Deposited {} paise into account {}", amountPaise, accountId);
        return mapper.toResponse(entry);
    }

    @Override
    @Transactional
    public LedgerEntryResponse withdraw(UUID accountId, long amountPaise) {
        Money.requireValidAmount(amountPaise);
        Account account = lockActive(accountId);
        Instant now = Instant.now(clock);
        account.debit(amountPaise, now);   // throws before anything is written if funds are short
        LedgerEntry entry = ledger.save(new LedgerEntry(accountId, LedgerEntryType.WITHDRAWAL,
                amountPaise, account.getBalancePaise(), null, now));
        log.info("Withdrew {} paise from account {}", amountPaise, accountId);
        return mapper.toResponse(entry);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<LedgerEntryResponse> getTransactions(UUID accountId, int page, int size) {
        find(accountId);   // 404 for an unknown account instead of an empty page
        // id as a tie-breaker keeps the order stable for entries created in the same instant
        PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<LedgerEntry> entries = ledger.findByAccountId(accountId, request);
        return new PageResponse<>(entries.getContent().stream().map(mapper::toResponse).toList(),
                entries.getNumber(), entries.getSize(), entries.getTotalElements(), entries.getTotalPages());
    }

    /** Loads the account with a row lock and refuses if it is not ACTIVE. */
    private Account lockActive(UUID accountId) {
        Account account = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
        if (!account.isActive()) {
            throw new AccountNotActiveException(accountId);
        }
        return account;
    }

    private Account find(UUID accountId) {
        return accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
    }
}
