package com.example.wallet.service;

import com.example.wallet.domain.IdempotencyScope;
import com.example.wallet.dto.AccountResponse;
import com.example.wallet.dto.LedgerEntryResponse;
import com.example.wallet.dto.TransferResponse;
import com.example.wallet.exception.IdempotencyKeyRequiredException;
import com.example.wallet.exception.InvalidIdempotencyKeyException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Entry point for every state-changing operation. It applies the idempotency policy
 * (which operations require a key, how the key is validated, what counts as "the same request")
 * and then delegates to the plain business services. Keeping this out of the controllers keeps
 * them free of logic; keeping it out of the business services keeps those free of HTTP concerns.
 *
 * <p>Policy: deposits and transfers REQUIRE an Idempotency-Key because a client that times out cannot
 * otherwise know whether money moved and would risk paying twice. Account creation accepts the header
 * but does not require it, because a duplicate empty account is harmless.
 */
@Service
public class WalletCommandService {

    static final int MAX_KEY_LENGTH = 255;
    private static final int CREATED = HttpStatus.CREATED.value();

    private final AccountService accounts;
    private final TransferService transfers;
    private final IdempotencyService idempotency;

    public WalletCommandService(AccountService accounts, TransferService transfers, IdempotencyService idempotency) {
        this.accounts = accounts;
        this.transfers = transfers;
        this.idempotency = idempotency;
    }

    /** Creates an account; idempotent only if a key is supplied. */
    public IdempotentResponse<AccountResponse> createAccount(String clientId, String idempotencyKey, String ownerName) {
        if (idempotencyKey == null) {
            return new IdempotentResponse<>(CREATED, accounts.createAccount(ownerName), false);
        }
        return idempotency.execute(clientId, validKey(idempotencyKey), IdempotencyScope.CREATE_ACCOUNT,
                "ownerName=" + ownerName.strip(), CREATED, AccountResponse.class,
                () -> accounts.createAccount(ownerName));
    }

    /** Deposits money; requires an Idempotency-Key. */
    public IdempotentResponse<LedgerEntryResponse> deposit(String clientId, String idempotencyKey, UUID accountId, long amountPaise) {
        return idempotency.execute(clientId, requiredKey(idempotencyKey), IdempotencyScope.DEPOSIT,
                accountId + "|" + amountPaise, CREATED, LedgerEntryResponse.class,
                () -> accounts.deposit(accountId, amountPaise));
    }

    /** Withdraws money; requires an Idempotency-Key. */
    public IdempotentResponse<LedgerEntryResponse> withdraw(String clientId, String idempotencyKey, UUID accountId, long amountPaise) {
        return idempotency.execute(clientId, requiredKey(idempotencyKey), IdempotencyScope.WITHDRAWAL,
                accountId + "|" + amountPaise, CREATED, LedgerEntryResponse.class,
                () -> accounts.withdraw(accountId, amountPaise));
    }

    /** Transfers money; requires an Idempotency-Key. */
    public IdempotentResponse<TransferResponse> transfer(String clientId, String idempotencyKey, UUID from, UUID to, long amountPaise) {
        return idempotency.execute(clientId, requiredKey(idempotencyKey), IdempotencyScope.TRANSFER,
                from + "|" + to + "|" + amountPaise, CREATED, TransferResponse.class,
                () -> transfers.transfer(from, to, amountPaise));
    }

    private String requiredKey(String key) {
        if (key == null) {
            throw new IdempotencyKeyRequiredException();
        }
        return validKey(key);
    }

    private String validKey(String key) {
        boolean visibleAscii = key.chars().allMatch(c -> c > 0x20 && c < 0x7f);
        if (key.isEmpty() || key.length() > MAX_KEY_LENGTH || !visibleAscii) {
            throw new InvalidIdempotencyKeyException(MAX_KEY_LENGTH);
        }
        return key;
    }
}
