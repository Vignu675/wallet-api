package com.example.wallet.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record TransferRequest(
        @NotNull(message = "fromAccountId is required") UUID fromAccountId,
        @NotNull(message = "toAccountId is required") UUID toAccountId,
        @NotNull(message = "amountPaise is required")
        @Positive(message = "amountPaise must be greater than zero")
        Long amountPaise) {
}
