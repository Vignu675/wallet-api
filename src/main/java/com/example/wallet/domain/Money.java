package com.example.wallet.domain;

import com.example.wallet.exception.InvalidAmountException;

/**
 * Rules for monetary amounts. All money in this service is a {@code long} number of paise
 * (1 INR = 100 paise); floating point and BigDecimal are deliberately never used.
 */
public final class Money {

    /** Largest amount accepted in a single operation: 10 billion INR. Keeps sums far from long overflow. */
    public static final long MAX_AMOUNT_PAISE = 1_000_000_000_000L;

    private Money() {
    }

    /**
     * Business rule: an amount must be strictly positive and at most {@link #MAX_AMOUNT_PAISE}.
     *
     * @throws InvalidAmountException if the amount is zero, negative or too large
     */
    public static long requireValidAmount(long amountPaise) {
        if (amountPaise <= 0) {
            throw new InvalidAmountException("Amount must be greater than zero paise");
        }
        if (amountPaise > MAX_AMOUNT_PAISE) {
            throw new InvalidAmountException("Amount must not exceed " + MAX_AMOUNT_PAISE + " paise");
        }
        return amountPaise;
    }
}
