package com.example.wallet.controller;

import com.example.wallet.dto.AccountResponse;
import com.example.wallet.dto.BalanceResponse;
import com.example.wallet.dto.CreateAccountRequest;
import com.example.wallet.dto.DepositRequest;
import com.example.wallet.dto.LedgerEntryResponse;
import com.example.wallet.dto.PageResponse;
import com.example.wallet.dto.WithdrawalRequest;
import com.example.wallet.security.ApiKeyAuthFilter;
import com.example.wallet.service.AccountService;
import com.example.wallet.service.IdempotentResponse;
import com.example.wallet.service.WalletCommandService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** HTTP adapter only: parses/validates the request and delegates to the service. */
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    static final String DEFAULT_PAGE_SIZE = "20";
    static final int MAX_PAGE_SIZE = 100;

    private final AccountService accountService;
    private final WalletCommandService commands;

    public AccountController(AccountService accountService, WalletCommandService commands) {
        this.accountService = accountService;
        this.commands = commands;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> create(
            @RequestAttribute(ApiKeyAuthFilter.CLIENT_ID_ATTRIBUTE) String clientId,
            @RequestHeader(value = IdempotentResponses.KEY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody CreateAccountRequest request) {
        IdempotentResponse<AccountResponse> result = commands.createAccount(clientId, idempotencyKey, request.ownerName());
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
            @RequestAttribute(ApiKeyAuthFilter.CLIENT_ID_ATTRIBUTE) String clientId,
            @RequestHeader(value = IdempotentResponses.KEY_HEADER, required = false) String idempotencyKey,
            @PathVariable UUID id,
            @Valid @RequestBody DepositRequest request) {
        return IdempotentResponses.toEntity(commands.deposit(clientId, idempotencyKey, id, request.amountPaise()), null);
    }

    @PostMapping("/{id}/withdrawals")
    public ResponseEntity<LedgerEntryResponse> withdraw(
            @RequestAttribute(ApiKeyAuthFilter.CLIENT_ID_ATTRIBUTE) String clientId,
            @RequestHeader(value = IdempotentResponses.KEY_HEADER, required = false) String idempotencyKey,
            @PathVariable UUID id,
            @Valid @RequestBody WithdrawalRequest request) {
        return IdempotentResponses.toEntity(commands.withdraw(clientId, idempotencyKey, id, request.amountPaise()), null);
    }

    /** Ledger history, newest first. */
    @GetMapping("/{id}/transactions")
    public PageResponse<LedgerEntryResponse> transactions(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be 0 or greater") int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE)
            @Min(value = 1, message = "size must be at least 1")
            @Max(value = MAX_PAGE_SIZE, message = "size must be at most " + MAX_PAGE_SIZE) int size) {
        return accountService.getTransactions(id, page, size);
    }
}
