package com.example.wallet.dto;

import com.example.wallet.domain.LedgerEntryType;
import java.time.Instant;
import java.util.UUID;

public record LedgerEntryResponse(
        UUID id,
        UUID accountId,
        LedgerEntryType type,
        long amountPaise,
        long balanceAfterPaise,
        UUID transferId,
        Instant createdAt) {
}
