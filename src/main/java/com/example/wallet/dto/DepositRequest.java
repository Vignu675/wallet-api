package com.example.wallet.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DepositRequest(
        @NotNull(message = "amountPaise is required")
        @Positive(message = "amountPaise must be greater than zero")
        Long amountPaise) {
}
