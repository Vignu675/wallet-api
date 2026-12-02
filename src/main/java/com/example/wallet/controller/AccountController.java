package com.example.wallet.controller;

import com.example.wallet.dto.AccountResponse;
import com.example.wallet.dto.BalanceResponse;
import com.example.wallet.dto.CreateAccountRequest;
import com.example.wallet.dto.DepositRequest;
import com.example.wallet.dto.LedgerEntryResponse;
import com.example.wallet.service.AccountService;
import com.example.wallet.service.IdempotentResponse;
import com.example.wallet.service.WalletCommandService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** HTTP adapter only: parses/validates the request and delegates to the service. */
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;
    private final WalletCommandService commands;

    public AccountController(AccountService accountService, WalletCommandService commands) {
        this.accountService = accountService;
        this.commands = commands;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> create(
            @RequestHeader(value = IdempotentResponses.KEY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody CreateAccountRequest request) {
        IdempotentResponse<AccountResponse> result = commands.createAccount(idempotencyKey, request.ownerName());
        return IdempotentResponses.toEntity(result, URI.create("/api/v1/accounts/" + result.body().id()));
    }

    @GetMapping("/{id}")
    public AccountResponse get(@PathVariable UUID id) {
        return accountService.getAccount(id);
    }

    @GetMapping("/{id}/balance")
    public BalanceResponse balance(@PathVariable UUID id) {
        return accountService.getBalance(id);
    }

    @PostMapping("/{id}/deposits")
    public ResponseEntity<LedgerEntryResponse> deposit(
            @RequestHeader(value = IdempotentResponses.KEY_HEADER, required = false) String idempotencyKey,
            @PathVariable UUID id,
            @Valid @RequestBody DepositRequest request) {
        return IdempotentResponses.toEntity(commands.deposit(idempotencyKey, id, request.amountPaise()), null);
    }
}
