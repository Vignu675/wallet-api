package com.example.wallet.service;

import com.example.wallet.domain.IdempotencyRecord;
import com.example.wallet.domain.IdempotencyScope;
import com.example.wallet.exception.IdempotencyConflictException;
import com.example.wallet.repository.IdempotencyRecordRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class IdempotencyServiceImpl implements IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyServiceImpl.class);

    /** One retry is enough: after a lost race the winner's committed record is guaranteed to exist. */
    private static final int MAX_ATTEMPTS = 2;

    private final IdempotencyRecordRepository records;
    private final TransactionTemplate transaction;
    private final ObjectMapper json;
    private final Clock clock;

    public IdempotencyServiceImpl(IdempotencyRecordRepository records, TransactionTemplate transaction,
                                  ObjectMapper json, Clock clock) {
        this.records = records;
        this.transaction = transaction;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public <T> IdempotentResponse<T> execute(String clientId, String key, IdempotencyScope scope, String fingerprint,
                                             int successStatus, Class<T> responseType, Supplier<T> action) {
        String requestHash = sha256(fingerprint);
        String storedScope = clientId + ":" + scope.name();
        for (int attempt = 1; ; attempt++) {
            try {
                return transaction.execute(txStatus ->
                        executeInTransaction(key, storedScope, requestHash, successStatus, responseType, action));
            } catch (DataIntegrityViolationException ex) {
                // Only retry if it really was a lost race on THIS key; any other violation is a real error.
                boolean lostRace = records.existsByIdempotencyKeyAndScope(key, storedScope);
                if (!lostRace || attempt >= MAX_ATTEMPTS) {
                    throw ex;
                }
                log.info("Concurrent request with the same idempotency key detected; replaying winner's response");
            }
        }
    }

    private <T> IdempotentResponse<T> executeInTransaction(String key, String scope, String requestHash,
                                                           int successStatus, Class<T> responseType,
                                                           Supplier<T> action) {
        Optional<IdempotencyRecord> existing = records.findByIdempotencyKeyAndScope(key, scope);
        if (existing.isPresent()) {
            return replay(existing.get(), key, requestHash, responseType);
        }
        T result = action.get();
        // saveAndFlush forces the INSERT now, so a lost race surfaces here and rolls everything back.
        records.saveAndFlush(new IdempotencyRecord(key, scope, requestHash, successStatus,
                serialize(result), Instant.now(clock)));
        return new IdempotentResponse<>(successStatus, result, false);
    }

    private <T> IdempotentResponse<T> replay(IdempotencyRecord stored, String key, String requestHash,
                                             Class<T> responseType) {
        if (!stored.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException(key);
        }
        log.info("Replaying stored response for an idempotency key in scope {}", stored.getScope());
        return new IdempotentResponse<>(stored.getResponseStatus(), deserialize(stored.getResponseBody(), responseType), true);
    }

    private String serialize(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize response for idempotency record", e);
        }
    }

    private <T> T deserialize(String body, Class<T> type) {
        try {
            return json.readValue(body, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read stored idempotent response", e);
        }
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }
}
