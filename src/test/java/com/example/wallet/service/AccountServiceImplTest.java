package com.example.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.wallet.domain.Account;
import com.example.wallet.domain.LedgerEntry;
import com.example.wallet.domain.LedgerEntryType;
import com.example.wallet.dto.AccountResponse;
import com.example.wallet.dto.LedgerEntryResponse;
import com.example.wallet.exception.AccountNotFoundException;
import com.example.wallet.exception.InvalidAmountException;
import com.example.wallet.mapper.WalletMapper;
import com.example.wallet.repository.AccountRepository;
import com.example.wallet.repository.LedgerEntryRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccountServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private AccountRepository accounts;
    private LedgerEntryRepository ledger;
    private AccountServiceImpl service;

    @BeforeEach
    void setUp() {
        accounts = mock(AccountRepository.class);
        ledger = mock(LedgerEntryRepository.class);
        when(accounts.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ledger.save(any(LedgerEntry.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new AccountServiceImpl(accounts, ledger, new WalletMapper(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void create_account_starts_active_with_zero_balance_and_trims_the_name() {
        AccountResponse response = service.createAccount("  Asha  ");

        assertThat(response.ownerName()).isEqualTo("Asha");
        assertThat(response.balancePaise()).isZero();
        assertThat(response.createdAt()).isEqualTo(NOW);
    }

    @Test
    void deposit_increases_balance_and_records_a_ledger_entry() {
        Account account = new Account("Asha", NOW);
        when(accounts.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));

        LedgerEntryResponse entry = service.deposit(account.getId(), 750);

        assertThat(account.getBalancePaise()).isEqualTo(750);
        assertThat(entry.type()).isEqualTo(LedgerEntryType.DEPOSIT);
        assertThat(entry.amountPaise()).isEqualTo(750);
        assertThat(entry.balanceAfterPaise()).isEqualTo(750);
    }

    @Test
    void deposit_to_unknown_account_is_refused() {
        UUID id = UUID.randomUUID();
        when(accounts.findByIdForUpdate(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deposit(id, 10)).isInstanceOf(AccountNotFoundException.class);
        verify(ledger, never()).save(any());
    }

    @Test
    void deposit_of_invalid_amount_is_refused() {
        assertThatThrownBy(() -> service.deposit(UUID.randomUUID(), 0)).isInstanceOf(InvalidAmountException.class);
        verify(accounts, never()).findByIdForUpdate(any());
    }

    @Test
    void deposit_that_would_overflow_the_balance_is_refused() {
        Account account = new Account("Asha", NOW);
        org.springframework.test.util.ReflectionTestUtils.setField(account, "balancePaise", Long.MAX_VALUE - 1);
        when(accounts.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> service.deposit(account.getId(), 2)).isInstanceOf(ArithmeticException.class);
        verify(ledger, never()).save(any());
    }

    @Test
    void withdraw_decreases_balance_and_records_a_ledger_entry() {
        Account account = fundedAccount(1_000);

        LedgerEntryResponse entry = service.withdraw(account.getId(), 400);

        assertThat(account.getBalancePaise()).isEqualTo(600);
        assertThat(entry.type()).isEqualTo(LedgerEntryType.WITHDRAWAL);
        assertThat(entry.balanceAfterPaise()).isEqualTo(600);
    }

    @Test
    void withdraw_beyond_the_balance_is_refused_and_writes_nothing() {
        Account account = fundedAccount(100);

        assertThatThrownBy(() -> service.withdraw(account.getId(), 101))
                .isInstanceOf(com.example.wallet.exception.InsufficientFundsException.class);

        assertThat(account.getBalancePaise()).isEqualTo(100);
        verify(ledger, never()).save(any());
    }

    @Test
    void withdraw_from_unknown_or_suspended_account_and_invalid_amounts_are_refused() {
        UUID unknown = UUID.randomUUID();
        when(accounts.findByIdForUpdate(unknown)).thenReturn(Optional.empty());
        Account suspended = fundedAccount(100);
        org.springframework.test.util.ReflectionTestUtils.setField(suspended, "status",
                com.example.wallet.domain.AccountStatus.SUSPENDED);

        assertThatThrownBy(() -> service.withdraw(unknown, 10)).isInstanceOf(AccountNotFoundException.class);
        assertThatThrownBy(() -> service.withdraw(suspended.getId(), 10))
                .isInstanceOf(com.example.wallet.exception.AccountNotActiveException.class);
        assertThatThrownBy(() -> service.withdraw(suspended.getId(), 0)).isInstanceOf(InvalidAmountException.class);
        verify(ledger, never()).save(any());
    }

    private Account fundedAccount(long balancePaise) {
        Account account = new Account("owner", NOW);
        org.springframework.test.util.ReflectionTestUtils.setField(account, "balancePaise", balancePaise);
        when(accounts.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        return account;
    }

    @Test
    void get_balance_of_unknown_account_is_refused() {
        UUID id = UUID.randomUUID();
        when(accounts.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getBalance(id)).isInstanceOf(AccountNotFoundException.class);
    }
}
