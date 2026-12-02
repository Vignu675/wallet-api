package com.example.wallet.controller;

import com.example.wallet.service.IdempotentResponse;
import java.net.URI;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;

/** Translates a service-layer {@link IdempotentResponse} into an HTTP response. */
final class IdempotentResponses {

    static final String KEY_HEADER = "Idempotency-Key";
    static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private IdempotentResponses() {
    }

    static <T> ResponseEntity<T> toEntity(IdempotentResponse<T> response, URI location) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatusCode.valueOf(response.status()));
        if (location != null) {
            builder.location(location);
        }
        if (response.replayed()) {
            builder.header(REPLAYED_HEADER, "true");
        }
        return builder.body(response.body());
    }
}
