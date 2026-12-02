package com.example.wallet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.wallet.exception.InsufficientFundsException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AccountTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void new_account_is_active_with_zero_balance() {
        Account account = new Account("Asha", NOW);

        assertThat(account.getBalancePaise()).isZero();
        assertThat(account.isActive()).isTrue();
        assertThat(account.getId()).isNotNull();
    }

    @Test
    void debit_down_to_exactly_zero_is_allowed() {
        Account account = new Account("Asha", NOW);
        account.credit(500, NOW);

        account.debit(500, NOW);

        assertThat(account.getBalancePaise()).isZero();
    }

    @Test
    void debit_beyond_balance_is_refused_and_balance_is_unchanged() {
        Account account = new Account("Asha", NOW);
        account.credit(500, NOW);

        assertThatThrownBy(() -> account.debit(501, NOW)).isInstanceOf(InsufficientFundsException.class);
        assertThat(account.getBalancePaise()).isEqualTo(500);
    }

    @Test
    void credit_that_would_overflow_is_refused_and_balance_is_unchanged() {
        Account account = new Account("Asha", NOW);
        ReflectionTestUtils.setField(account, "balancePaise", Long.MAX_VALUE - 5);

        assertThatThrownBy(() -> account.credit(6, NOW)).isInstanceOf(ArithmeticException.class);
        assertThat(account.getBalancePaise()).isEqualTo(Long.MAX_VALUE - 5);
    }
}
