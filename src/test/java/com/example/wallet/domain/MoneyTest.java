package com.example.wallet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.wallet.exception.InvalidAmountException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @ParameterizedTest
    @ValueSource(longs = {1, 100, Money.MAX_AMOUNT_PAISE})
    void accepts_amounts_within_bounds(long amount) {
        assertThat(Money.requireValidAmount(amount)).isEqualTo(amount);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE, Money.MAX_AMOUNT_PAISE + 1, Long.MAX_VALUE})
    void rejects_zero_negative_and_too_large_amounts(long amount) {
        assertThatThrownBy(() -> Money.requireValidAmount(amount)).isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void invalid_amount_maps_to_stable_code() {
        assertThatThrownBy(() -> Money.requireValidAmount(0))
                .isInstanceOfSatisfying(InvalidAmountException.class,
                        e -> assertThat(e.getCode()).isEqualTo("INVALID_AMOUNT"));
    }
}
