-- One row per successfully completed idempotent request. Written in the SAME transaction as the
-- money movement, so "the effect happened" and "the key is recorded" are atomic.
CREATE TABLE idempotency_records (
    id               UUID                     PRIMARY KEY,
    idempotency_key  VARCHAR(255)             NOT NULL,
    scope            VARCHAR(50)              NOT NULL,
    request_hash     VARCHAR(64)              NOT NULL,
    response_status  INTEGER                  NOT NULL,
    response_body    VARCHAR(4000)            NOT NULL,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    -- The final arbiter when two identical requests race: only one insert can win.
    CONSTRAINT uq_idempotency_key_scope UNIQUE (idempotency_key, scope)
);
