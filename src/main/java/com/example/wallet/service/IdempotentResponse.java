package com.example.wallet.service;

/**
 * Outcome of an idempotent operation.
 *
 * @param status   HTTP status of the original (first) execution
 * @param body     the response body, identical on first execution and on every replay
 * @param replayed true if this was served from the stored record and caused no new effect
 */
public record IdempotentResponse<T>(int status, T body, boolean replayed) {
}
