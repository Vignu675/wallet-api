package com.example.wallet.dto;

import com.example.wallet.domain.TransferStatus;
import java.time.Instant;
import java.util.UUID;

public record TransferResponse(
        UUID id,
        UUID fromAccountId,
        UUID toAccountId,
        long amountPaise,
        TransferStatus status,
        Instant createdAt) {
}
