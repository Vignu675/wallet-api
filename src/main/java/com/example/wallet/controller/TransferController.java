package com.example.wallet.controller;

import com.example.wallet.dto.TransferRequest;
import com.example.wallet.dto.TransferResponse;
import com.example.wallet.security.ApiKeyAuthFilter;
import com.example.wallet.service.IdempotentResponse;
import com.example.wallet.service.TransferService;
import com.example.wallet.service.WalletCommandService;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {

    private final TransferService transferService;
    private final WalletCommandService commands;

    public TransferController(TransferService transferService, WalletCommandService commands) {
        this.transferService = transferService;
        this.commands = commands;
    }

    @PostMapping
    public ResponseEntity<TransferResponse> transfer(
            @RequestAttribute(ApiKeyAuthFilter.CLIENT_ID_ATTRIBUTE) String clientId,
            @RequestHeader(value = IdempotentResponses.KEY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        IdempotentResponse<TransferResponse> result = commands.transfer(clientId, idempotencyKey,
                request.fromAccountId(), request.toAccountId(), request.amountPaise());
        return IdempotentResponses.toEntity(result, URI.create("/api/v1/transfers/" + result.body().id()));
    }

    @GetMapping("/{id}")
    public TransferResponse get(@PathVariable UUID id) {
        return transferService.getTransfer(id);
    }
}
