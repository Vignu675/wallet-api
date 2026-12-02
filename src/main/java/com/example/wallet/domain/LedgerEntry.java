package com.example.wallet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * One append-only line in an account's history. Every balance change writes exactly one entry
 * in the same database transaction, so the ledger can always be reconciled with the balance.
 */
@Entity
@Immutable
@Table(name = "ledger_entries")
public class LedgerEntry {

    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LedgerEntryType type;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(name = "balance_after_paise", nullable = false)
    private long balanceAfterPaise;

    /** Set for transfer entries; null for deposits and withdrawals. */
    @Column(name = "transfer_id")
    private UUID transferId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LedgerEntry() {
        // required by JPA
    }

    public LedgerEntry(UUID accountId, LedgerEntryType type, long amountPaise,
                       long balanceAfterPaise, UUID transferId, Instant now) {
        this.id = UUID.randomUUID();
        this.accountId = accountId;
        this.type = type;
        this.amountPaise = amountPaise;
        this.balanceAfterPaise = balanceAfterPaise;
        this.transferId = transferId;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public LedgerEntryType getType() {
        return type;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public long getBalanceAfterPaise() {
        return balanceAfterPaise;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
