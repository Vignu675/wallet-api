package com.example.wallet.service;

import com.example.wallet.domain.IdempotencyScope;
import java.util.function.Supplier;

public interface IdempotencyService {

    /**
     * Runs {@code action} at most once per ({@code key}, {@code scope}), and returns the same
     * response on every call.
     * <ul>
     *   <li>First call: runs the action and stores the response, both in ONE database transaction,
     *       so the effect and the record either both exist or neither does.</li>
     *   <li>Same key, same payload: returns the stored response; the action does not run.</li>
     *   <li>Same key, different payload: refused, because the client is misusing the key.</li>
     *   <li>Two identical requests racing: the unique constraint lets exactly one commit; the loser
     *       is rolled back completely (including any money it moved) and replays the winner's response.</li>
     * </ul>
     * If the action throws (for example insufficient funds), nothing is stored, so a later retry
     * with the same key is evaluated afresh.
     *
     * @param clientId    identifies the caller (derived from their API key). Keys are scoped per client, so two
     *                    clients may use the same key string without ever seeing each other's responses.
     * @param fingerprint canonical description of the request payload, hashed for comparison
     * @throws com.example.wallet.exception.IdempotencyConflictException if the key was used with a different payload
     */
    <T> IdempotentResponse<T> execute(String clientId, String key, IdempotencyScope scope, String fingerprint,
                                      int successStatus, Class<T> responseType, Supplier<T> action);
}
