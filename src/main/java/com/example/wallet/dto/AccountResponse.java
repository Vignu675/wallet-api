package com.example.wallet.dto;

import com.example.wallet.domain.AccountStatus;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        String ownerName,
        long balancePaise,
        AccountStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
