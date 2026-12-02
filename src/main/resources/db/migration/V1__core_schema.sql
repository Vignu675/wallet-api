-- Money is always stored as BIGINT paise (integer minor units). Never DECIMAL/FLOAT.
CREATE TABLE accounts (
    id            UUID                     PRIMARY KEY,
    owner_name    VARCHAR(100)             NOT NULL,
    balance_paise BIGINT                   NOT NULL,
    status        VARCHAR(20)              NOT NULL,
    version       BIGINT                   NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_accounts_balance_non_negative CHECK (balance_paise >= 0)
);

CREATE TABLE transfers (
    id              UUID                     PRIMARY KEY,
    from_account_id UUID                     NOT NULL REFERENCES accounts (id),
    to_account_id   UUID                     NOT NULL REFERENCES accounts (id),
    amount_paise    BIGINT                   NOT NULL,
    status          VARCHAR(20)              NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_transfers_amount_positive CHECK (amount_paise > 0),
    CONSTRAINT ck_transfers_distinct_accounts CHECK (from_account_id <> to_account_id)
);

-- Append-only: rows are inserted, never updated or deleted.
CREATE TABLE ledger_entries (
    id                   UUID                     PRIMARY KEY,
    account_id           UUID                     NOT NULL REFERENCES accounts (id),
    type                 VARCHAR(20)              NOT NULL,
    amount_paise         BIGINT                   NOT NULL,
    balance_after_paise  BIGINT                   NOT NULL,
    transfer_id          UUID                     REFERENCES transfers (id),
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_ledger_amount_positive CHECK (amount_paise > 0),
    CONSTRAINT ck_ledger_balance_non_negative CHECK (balance_after_paise >= 0)
);

CREATE INDEX ix_ledger_account_created ON ledger_entries (account_id, created_at DESC, id DESC);
CREATE INDEX ix_transfers_from ON transfers (from_account_id);
CREATE INDEX ix_transfers_to ON transfers (to_account_id);
