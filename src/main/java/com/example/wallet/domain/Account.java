package com.example.wallet.domain;

import com.example.wallet.exception.InsufficientFundsException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/**
 * A wallet account. The balance can only change through {@link #credit} and {@link #debit},
 * which enforce the "never below zero" and "never overflow" invariants.
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    private UUID id;

    @Column(name = "owner_name", nullable = false)
    private String ownerName;

    @Column(name = "balance_paise", nullable = false)
    private long balancePaise;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status;

    /** Optimistic-lock safety net; the primary protection is the pessimistic row lock. */
    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Account() {
        // required by JPA
    }

    public Account(String ownerName, Instant now) {
        this.id = UUID.randomUUID();
        this.ownerName = ownerName;
        this.balancePaise = 0;
        this.status = AccountStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * Adds money to the balance.
     *
     * @throws ArithmeticException if the new balance would overflow a long (mapped to HTTP 422)
     */
    public void credit(long amountPaise, Instant now) {
        this.balancePaise = Math.addExact(this.balancePaise, amountPaise);
        this.updatedAt = now;
    }

    /**
     * Removes money from the balance.
     *
     * @throws InsufficientFundsException if the balance is smaller than the amount
     */
    public void debit(long amountPaise, Instant now) {
        if (balancePaise < amountPaise) {
            throw new InsufficientFundsException(id, balancePaise, amountPaise);
        }
        this.balancePaise -= amountPaise;
        this.updatedAt = now;
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public long getBalancePaise() {
        return balancePaise;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
