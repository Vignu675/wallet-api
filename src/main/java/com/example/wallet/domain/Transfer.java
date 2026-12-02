package com.example.wallet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** A completed movement of money between two accounts. Immutable once written. */
@Entity
@Immutable
@Table(name = "transfers")
public class Transfer extends AppendOnlyEntity {

    @Column(name = "from_account_id", nullable = false)
    private UUID fromAccountId;

    @Column(name = "to_account_id", nullable = false)
    private UUID toAccountId;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransferStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Transfer() {
        // required by JPA
    }

    public Transfer(UUID fromAccountId, UUID toAccountId, long amountPaise, Instant now) {
        super(UUID.randomUUID());
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amountPaise = amountPaise;
        this.status = TransferStatus.COMPLETED;
        this.createdAt = now;
    }

    public UUID getFromAccountId() {
        return fromAccountId;
    }

    public UUID getToAccountId() {
        return toAccountId;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
