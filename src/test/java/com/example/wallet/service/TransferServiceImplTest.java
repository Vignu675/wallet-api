package com.example.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.wallet.domain.Account;
import com.example.wallet.domain.AccountStatus;
import com.example.wallet.domain.LedgerEntry;
import com.example.wallet.domain.LedgerEntryType;
import com.example.wallet.domain.Money;
import com.example.wallet.domain.Transfer;
import com.example.wallet.dto.TransferResponse;
import com.example.wallet.exception.AccountNotActiveException;
import com.example.wallet.exception.AccountNotFoundException;
import com.example.wallet.exception.InsufficientFundsException;
import com.example.wallet.exception.InvalidAmountException;
import com.example.wallet.exception.SameAccountTransferException;
import com.example.wallet.mapper.WalletMapper;
import com.example.wallet.repository.AccountRepository;
import com.example.wallet.repository.LedgerEntryRepository;
import com.example.wallet.repository.TransferRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class TransferServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private AccountRepository accounts;
    private TransferRepository transfers;
    private LedgerEntryRepository ledger;
    private TransferServiceImpl service;

    @BeforeEach
    void setUp() {
        accounts = mock(AccountRepository.class);
        transfers = mock(TransferRepository.class);
        ledger = mock(LedgerEntryRepository.class);
        when(transfers.save(any(Transfer.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new TransferServiceImpl(accounts, transfers, ledger, new WalletMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void successful_transfer_moves_money_and_writes_two_ledger_entries() {
        Account from = stored(1_000);
        Account to = stored(250);

        TransferResponse response = service.transfer(from.getId(), to.getId(), 400);

        assertThat(from.getBalancePaise()).isEqualTo(600);
        assertThat(to.getBalancePaise()).isEqualTo(650);
        assertThat(response.amountPaise()).isEqualTo(400);

        ArgumentCaptor<LedgerEntry> entries = ArgumentCaptor.forClass(LedgerEntry.class);
        verify(ledger, org.mockito.Mockito.times(2)).save(entries.capture());
        List<LedgerEntry> saved = entries.getAllValues();
        assertThat(saved).extracting(LedgerEntry::getType)
                .containsExactly(LedgerEntryType.TRANSFER_DEBIT, LedgerEntryType.TRANSFER_CREDIT);
        assertThat(saved).extracting(LedgerEntry::getBalanceAfterPaise).containsExactly(600L, 650L);
        assertThat(saved).extracting(LedgerEntry::getTransferId).containsOnly(response.id());
    }

    @Test
    void refuses_when_funds_are_insufficient_and_writes_nothing() {
        Account from = stored(100);
        Account to = stored(0);

        assertThatThrownBy(() -> service.transfer(from.getId(), to.getId(), 101))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(from.getBalancePaise()).isEqualTo(100);
        assertThat(to.getBalancePaise()).isZero();
        verify(transfers, never()).save(any());
        verify(ledger, never()).save(any());
    }

    @Test
    void refuses_transfer_to_same_account_before_touching_the_database() {
        UUID id = UUID.randomUUID();

        assertThatThrownBy(() -> service.transfer(id, id, 10)).isInstanceOf(SameAccountTransferException.class);

        verifyNoInteractions(accounts, transfers, ledger);
    }

    @Test
    void refuses_when_source_account_is_unknown() {
        Account to = stored(0);
        UUID unknown = UUID.randomUUID();
        when(accounts.findByIdForUpdate(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(unknown, to.getId(), 10))
                .isInstanceOf(AccountNotFoundException.class);
        verify(ledger, never()).save(any());
    }

    @Test
    void refuses_when_destination_account_is_unknown() {
        Account from = stored(500);
        UUID unknown = UUID.randomUUID();
        when(accounts.findByIdForUpdate(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(from.getId(), unknown, 10))
                .isInstanceOf(AccountNotFoundException.class);
        assertThat(from.getBalancePaise()).isEqualTo(500);
        verify(ledger, never()).save(any());
    }

    @Test
    void refuses_when_an_account_is_not_active() {
        Account from = stored(500);
        Account to = stored(0);
        ReflectionTestUtils.setField(to, "status", AccountStatus.SUSPENDED);

        assertThatThrownBy(() -> service.transfer(from.getId(), to.getId(), 10))
                .isInstanceOf(AccountNotActiveException.class);
        verify(ledger, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -5, Money.MAX_AMOUNT_PAISE + 1})
    void refuses_invalid_amounts_before_touching_the_database(long amount) {
        assertThatThrownBy(() -> service.transfer(UUID.randomUUID(), UUID.randomUUID(), amount))
                .isInstanceOf(InvalidAmountException.class);

        verifyNoInteractions(accounts, transfers, ledger);
    }

    @Test
    void refuses_when_credit_would_overflow_the_destination_balance() {
        Account from = stored(1_000);
        Account to = stored(0);
        ReflectionTestUtils.setField(to, "balancePaise", Long.MAX_VALUE - 5);

        // Propagating the exception rolls the surrounding transaction back, so nothing is persisted.
        assertThatThrownBy(() -> service.transfer(from.getId(), to.getId(), 6))
                .isInstanceOf(ArithmeticException.class);
        verify(transfers, never()).save(any());
        verify(ledger, never()).save(any());
    }

    @Test
    void locks_accounts_in_ascending_id_order_whatever_the_direction() {
        Account a = stored(100);
        Account b = stored(100);
        Account low = a.getId().compareTo(b.getId()) < 0 ? a : b;
        Account high = low == a ? b : a;

        service.transfer(high.getId(), low.getId(), 10);   // "backwards" transfer

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(accounts);
        order.verify(accounts).findByIdForUpdate(low.getId());
        order.verify(accounts).findByIdForUpdate(high.getId());
    }

    @Test
    void get_transfer_throws_when_missing() {
        UUID id = UUID.randomUUID();
        when(transfers.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTransfer(id))
                .isInstanceOf(com.example.wallet.exception.TransferNotFoundException.class);
    }

    /** Builds an ACTIVE account with the given balance and registers it with the mocked repository. */
    private Account stored(long balancePaise) {
        Account account = new Account("owner", NOW);
        ReflectionTestUtils.setField(account, "balancePaise", balancePaise);
        when(accounts.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        return account;
    }
}
