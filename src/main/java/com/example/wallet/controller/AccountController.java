package com.example.wallet.controller;

import com.example.wallet.dto.AccountResponse;
import com.example.wallet.dto.BalanceResponse;
import com.example.wallet.dto.CreateAccountRequest;
import com.example.wallet.dto.DepositRequest;
import com.example.wallet.dto.LedgerEntryResponse;
import com.example.wallet.service.AccountService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** HTTP adapter only: parses/validates the request and delegates to the service. */
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        AccountResponse created = accountService.createAccount(request.ownerName());
        return ResponseEntity.created(URI.create("/api/v1/accounts/" + created.id())).body(created);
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
    public ResponseEntity<LedgerEntryResponse> deposit(@PathVariable UUID id,
                                                       @Valid @RequestBody DepositRequest request) {
        LedgerEntryResponse entry = accountService.deposit(id, request.amountPaise());
        return ResponseEntity.status(201).body(entry);
    }
}
