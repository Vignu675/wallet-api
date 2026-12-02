package com.example.wallet.dto;

import java.util.UUID;

public record BalanceResponse(UUID accountId, long balancePaise) {
}
