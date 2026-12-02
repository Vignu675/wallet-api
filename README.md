# Wallet API

A small wallet service where **correctness of money movement comes first**. Accounts hold a balance in
**paise** (integer minor units, 100 paise = 1 INR). You can create accounts, deposit, withdraw, and
transfer between accounts. A balance can never go below zero, a transfer is all-or-nothing, a request
sent twice has the effect of one, and data survives a restart. Hundreds of concurrent transfers are
checked, in tests, to neither create nor destroy a single paisa.

- **Live API:** `LIVE_URL_PLACEHOLDER` (the first request after idle can take about a minute: free hosting sleeps)
- **Try it in the browser (Swagger UI):** `LIVE_URL_PLACEHOLDER/swagger-ui.html`, click **Authorize** and enter the API key you were given
- **Health:** `LIVE_URL_PLACEHOLDER/actuator/health` (public)

Java 21, Spring Boot 3.5, Spring Data JPA, Flyway, H2 (local) / PostgreSQL (hosted), JUnit 5. No Lombok.

---

## 1. Run it (one command)

You need Java 21. The Maven wrapper downloads everything else.

```bash
WALLET_API_KEYS=demo-key ./mvnw spring-boot:run
```

The API is now on http://localhost:8080 and Swagger UI on http://localhost:8080/swagger-ui.html.
Data is stored in `./data/` (file-based H2) and survives restarts.

Or with Docker (runs the same Postgres setup as the hosted version):

```bash
WALLET_API_KEYS=demo-key docker compose up --build
```

`WALLET_API_KEYS` is a comma-separated list of accepted API keys. It is required: with no keys every
`/api` call is rejected (fail closed). Use a long random value anywhere that is not your laptop
(`openssl rand -hex 24`).

Run the tests: `./mvnw verify`

## 2. Try it (copy and paste)

```bash
BASE=http://localhost:8080
KEY='X-API-Key: demo-key'
JSON='Content-Type: application/json'

# Two accounts
curl -s -X POST $BASE/api/v1/accounts -H "$KEY" -H "$JSON" -d '{"ownerName":"Alice"}'
curl -s -X POST $BASE/api/v1/accounts -H "$KEY" -H "$JSON" -d '{"ownerName":"Bob"}'
ALICE=<id from the first response>    BOB=<id from the second response>
```
```json
{"id":"a25cd90c-d731-4afe-9500-17fb85c53eb2","ownerName":"Alice","balancePaise":0,"status":"ACTIVE","createdAt":"2026-12-02T06:39:28.721224Z","updatedAt":"2026-12-02T06:39:28.721224Z"}
```

**Deposit 500.00 INR** (deposits, withdrawals and transfers require an `Idempotency-Key`):
```bash
curl -s -X POST $BASE/api/v1/accounts/$ALICE/deposits -H "$KEY" -H "$JSON" \
  -H 'Idempotency-Key: dep-001' -d '{"amountPaise":50000}'
```
```json
{"id":"36e6e08f-…","accountId":"a25cd90c-…","type":"DEPOSIT","amountPaise":50000,"balanceAfterPaise":50000,"transferId":null,"createdAt":"2026-12-02T06:39:29.126753Z"}
```

**Transfer 120.00 INR** (`201 Created`):
```bash
curl -s -X POST $BASE/api/v1/transfers -H "$KEY" -H "$JSON" -H 'Idempotency-Key: xfer-001' \
  -d "{\"fromAccountId\":\"$ALICE\",\"toAccountId\":\"$BOB\",\"amountPaise\":12000}"
```
```json
{"id":"49effdbf-…","fromAccountId":"a25cd90c-…","toAccountId":"493ecad0-…","amountPaise":12000,"status":"COMPLETED","createdAt":"2026-12-02T06:39:29.231114Z"}
```

**Retry the exact same request** (network hiccup?). Same status and body, header `Idempotent-Replayed: true`, and **no second transfer**:
```bash
curl -si -X POST $BASE/api/v1/transfers -H "$KEY" -H "$JSON" -H 'Idempotency-Key: xfer-001' \
  -d "{\"fromAccountId\":\"$ALICE\",\"toAccountId\":\"$BOB\",\"amountPaise\":12000}"
# HTTP/1.1 201   Idempotent-Replayed: true   (same JSON body as above)
```

**Same key, different payload** is rejected (`422`):
```json
{"type":"about:blank","title":"Unprocessable Entity","status":422,"detail":"Idempotency-Key 'xfer-001' was already used with a different request payload","instance":"/api/v1/transfers","code":"IDEMPOTENCY_KEY_REUSED","requestId":"5be5cf00-…"}
```

**Refused transfer: not enough money** (`422`, and nothing changes):
```bash
curl -s -X POST $BASE/api/v1/transfers -H "$KEY" -H "$JSON" -H 'Idempotency-Key: xfer-002' \
  -d "{\"fromAccountId\":\"$ALICE\",\"toAccountId\":\"$BOB\",\"amountPaise\":9000000}"
```
```json
{"type":"about:blank","title":"Unprocessable Entity","status":422,"detail":"Account a25cd90c-… has 38000 paise, cannot debit 9000000","instance":"/api/v1/transfers","code":"INSUFFICIENT_FUNDS","requestId":"fb66ea16-…"}
```

**Balances** (Alice 500.00 - 120.00, Bob 120.00; the retry and the refusal moved nothing):
```bash
curl -s $BASE/api/v1/accounts/$ALICE/balance -H "$KEY"   # {"accountId":"a25cd90c-…","balancePaise":38000}
curl -s $BASE/api/v1/accounts/$BOB/balance   -H "$KEY"   # {"accountId":"493ecad0-…","balancePaise":12000}
```

Also: `POST /api/v1/accounts/{id}/withdrawals`, `GET /api/v1/accounts/{id}/transactions?page=0&size=20`
(newest first), `GET /api/v1/transfers/{id}`. A missing key is `401`, a missing `Idempotency-Key`
is `400`:
```json
{"type":"about:blank","title":"Unauthorized","status":401,"detail":"A valid API key is required in the X-API-Key header","instance":"/api/v1/accounts/…/balance","code":"UNAUTHORIZED","requestId":"7930dfe7-…"}
```

## 3. API reference

All endpoints are under `/api/v1` and need the `X-API-Key` header. Errors are RFC 7807 problem
details with a stable `code` field (and a `requestId` you can quote).

| Method and path | Purpose | Idempotency-Key | Success | Error statuses |
|---|---|---|---|---|
| `POST /accounts` | Create an account (starts at 0, ACTIVE) | optional | 201 | 400 validation, 401, 422 key reused |
| `GET /accounts/{id}` | Account details and balance | n/a | 200 | 401, 404 |
| `GET /accounts/{id}/balance` | Balance only | n/a | 200 | 401, 404 |
| `POST /accounts/{id}/deposits` | Add money | **required** | 201 | 400, 401, 404, 422 (invalid amount, overflow, inactive account, key reused) |
| `POST /accounts/{id}/withdrawals` | Remove money; cannot go below zero | **required** | 201 | 400, 401, 404, 422 (`INSUFFICIENT_FUNDS`, ...) |
| `POST /transfers` | Move money between two accounts, atomically | **required** | 201 | 400, 401, 404, 422 (`INSUFFICIENT_FUNDS`, `SAME_ACCOUNT_TRANSFER`, `ACCOUNT_NOT_ACTIVE`, ...) |
| `GET /transfers/{id}` | Fetch a transfer | n/a | 200 | 401, 404 |
| `GET /accounts/{id}/transactions` | Ledger history, newest first. `page` (default 0), `size` (1 to 100, default 20) | n/a | 200 | 400 bad paging, 401, 404 |
| `GET /actuator/health` (outside `/api`) | Liveness, public | n/a | 200 | n/a |

Error codes: `VALIDATION_FAILED`, `MALFORMED_REQUEST`, `UNAUTHORIZED`, `ACCOUNT_NOT_FOUND`,
`TRANSFER_NOT_FOUND`, `INSUFFICIENT_FUNDS`, `INVALID_AMOUNT`, `SAME_ACCOUNT_TRANSFER`,
`ACCOUNT_NOT_ACTIVE`, `BALANCE_OVERFLOW`, `IDEMPOTENCY_KEY_REQUIRED`, `IDEMPOTENCY_KEY_INVALID`,
`IDEMPOTENCY_KEY_REUSED`, `CONCURRENT_UPDATE`, `INTERNAL_ERROR`.

## 4. Architecture

```mermaid
flowchart LR
    client([Client]) -->|X-API-Key, Idempotency-Key| rid[RequestIdFilter<br/>MDC correlation id]
    rid --> auth[ApiKeyAuthFilter<br/>constant-time check]
    auth --> ctl[Controllers<br/>no business logic]
    ctl --> cmd[WalletCommandService<br/>idempotency policy]
    cmd --> idem[IdempotencyService<br/>one transaction]
    idem --> svc[AccountService / TransferService<br/>business rules]
    svc --> repo[Repositories<br/>SELECT ... FOR UPDATE]
    repo --> db[(H2 file / PostgreSQL<br/>Flyway migrations)]
    ctl -. exceptions .-> adv[GlobalExceptionHandler<br/>RFC 7807 + code]
```

Package structure (`com.example.wallet`):

| Package | Responsibility |
|---|---|
| `controller` | HTTP only: parse, validate, call a service, set status and headers |
| `service` | Business rules and the **only** `@Transactional` boundaries. `WalletCommandService` applies idempotency policy; `AccountService` and `TransferService` hold the money rules; `IdempotencyService` makes "effect + record" atomic |
| `repository` | Spring Data interfaces. `findByIdForUpdate` is the pessimistic row lock |
| `domain` | Entities and rules that protect invariants (`Account.debit` refuses to go below zero; `Money` guards amounts) |
| `dto` / `mapper` | Immutable request/response records. Entities never leave the service layer |
| `exception` | One exception hierarchy plus the single `@RestControllerAdvice` |
| `security` | API-key filter, constant-time authenticator, request-id filter |
| `config` | Clock, OpenAPI, and the `DATABASE_URL` converter for hosted Postgres |

## 5. Key design decisions

**Money is `long` paise, never floating point.** `0.1 + 0.2 != 0.3` in a `double`. An integer number of
paise is exact and cheap. `Money` rejects amounts <= 0 and > 10^12 paise (10 billion INR) per operation,
and balances use `Math.addExact`, so an overflow is a clean `422 BALANCE_OVERFLOW` instead of a silently
wrapped negative number.

**Append-only ledger.** Every balance change inserts a `LedgerEntry` (type, amount, `balanceAfter`,
transfer id) in the **same database transaction** as the balance update. The ledger is the audit trail,
and it must always replay to the stored balance; tests check exactly that.

**Pessimistic locking with ordered locks.** A transfer locks both account rows with `SELECT ... FOR UPDATE`,
always in ascending id order, whichever direction the money flows. Two opposite transfers (A to B, B to A)
therefore queue instead of deadlocking.
Why pessimistic rather than optimistic retry for a wallet?
- *Hot accounts.* A popular account gets many simultaneous writes. Optimistic locking makes all but one
  fail and retry, which under contention wastes work and can starve a request. Pessimistic locking makes
  them wait their turn, briefly.
- *The check and the write must see the same balance.* Lock first, then check "enough funds", then write:
  no window in between.
- *No retry plumbing* in the service or on the client for an expected condition.

Tradeoffs: locks are held for the length of a short transaction (so transactions stay small and do no
network calls); waiting threads hold database connections (a pool-sizing concern); it does not scale
across shards without more design; and a coding mistake (locking in a different order somewhere) reintroduces
deadlocks, which is why a stress test guards it. `@Version` on `Account` is a second safety net: if any
code path ever updated an account without the lock, the write fails with `409 CONCURRENT_UPDATE` instead
of silently losing an update. A database `CHECK (balance_paise >= 0)` is a third.

**Idempotency.** `Idempotency-Key` + a hash of the request payload identify a request, scoped per API
key and per operation. In **one transaction** the service looks the key up; if found it replays the
stored response (same payload) or refuses (different payload); if not found it runs the money movement and
inserts the record. A `UNIQUE (key, scope)` constraint settles a race: of two identical simultaneous
requests only one insert can win. The loser is rolled back completely (its money movement too), retries once,
and replays the winner's stored response. So the effect and the record exist together or not at all.
Decisions: **deposits, withdrawals and transfers require the header** (a client that times out cannot
otherwise tell whether money moved); account creation accepts it but does not require it (a duplicate empty
account is harmless). **Refusals are not stored**, so a transfer refused for insufficient funds can
succeed on a retry once the account is topped up.

**Error model.** One `@RestControllerAdvice` turns every failure into an RFC 7807 `ProblemDetail` with a
stable machine-readable `code`. 400 = malformed or invalid request, 401 = no or bad key,
404 = unknown resource, 409 = concurrent modification, 422 = a well-formed request refused by a business rule.

**Why H2 locally and PostgreSQL in production.** H2 (file mode, PostgreSQL compatibility mode) gives reviewers
zero-setup persistence and tests that run anywhere with one command. Hosted free tiers wipe local disks on
redeploy, so the live service uses PostgreSQL via the `postgres` profile and `DATABASE_URL`. The schema
comes from Flyway migrations on both (`ddl-auto=validate`, never `update`). Caveat: H2 is not Postgres, see
"What I skipped".

## 6. How correctness is verified

Run `./mvnw verify`: 91 tests, no network or database to set up.

| Test | What it proves |
|---|---|
| `transfer_succeeds_and_moves_money_correctly` | A transfer moves exactly the amount, conserves the total, and writes the matching debit and credit ledger entries |
| `transfer_is_refused_when_balance_would_go_below_zero` | Returns 422 `INSUFFICIENT_FUNDS` **and** balances, ledger rows and transfer rows are exactly unchanged |
| `TransferServiceImplTest`, `AccountServiceImplTest`, `AccountTest`, `MoneyTest` | Unit level: success, insufficient funds, same account, unknown account, inactive account, invalid amount, overflow, exact-balance edge, lock order |
| `AccountApiIntegrationTest`, `TransferApiIntegrationTest`, `WithdrawalAndHistoryApiIntegrationTest` | Every endpoint over HTTP incl. validation errors, status codes, pagination and newest-first ordering |
| `ApiKeySecurityIntegrationTest`, `ApiKeyAuthenticatorTest` | Missing/wrong key gives 401 on every `/api` route; health, Swagger and OpenAPI stay public; the key never appears in logs; request ids are echoed and sanitised; two clients using the same idempotency key do not collide |
| `IdempotencyApiIntegrationTest` | Same key + payload gives one effect (same body, `Idempotent-Replayed`); different payload rejected; required header; **12 simultaneous identical requests give exactly one effect** for transfers, deposits and account creation |
| `ConcurrentTransfersIntegrationTest` | 800 random transfers plus 600 opposite-direction transfers between one pair, from 16 threads released by a latch: no deadlock (bounded wait), no negative balance, total before == total after. A mixed deposit/withdrawal/transfer run checks total == before + deposits - withdrawals |
| `LedgerInvariants` (used by the above and `LedgerReconciliationIntegrationTest`) | Queried straight from the database: sum of balances == deposits - withdrawals; replaying each account's ledger gives its balance; each transfer has exactly one matching debit and credit |
| `PersistenceRestartTest` | Boots the real app on a DB file, writes money, shuts it down, boots a **new** app on the same file: accounts, balances, ledger and transfer are all still there and migrations did not re-run |
| `DatabaseUrlEnvironmentPostProcessorTest` | The hosted `postgres://` URL is converted to a JDBC URL correctly |

**Also run against real PostgreSQL 16** (throwaway Docker container; not part of `./mvnw verify`, which stays one command with
no Docker needed): the transfer, idempotency (including the simultaneous-request races), withdrawal/history, ledger and stress
tests (31 tests) all pass, and `docker compose up` was exercised end to end: both migrations applied, 20 simultaneous
identical requests gave exactly one transfer, and balances survived restarting the app and then the whole stack.
Exact commands: `docker run -d --rm -p 55432:5432 -e POSTGRES_USER=itest -e POSTGRES_PASSWORD=itest-local -e POSTGRES_DB=wallet postgres:16-alpine`, then
`./mvnw test -Dtest='Concurrent*,Idempotency*,Transfer*' -Dspring.datasource.url=jdbc:postgresql://localhost:55432/wallet -Dspring.datasource.username=itest -Dspring.datasource.password=itest-local`.

Checking the checks: I temporarily changed the lock order to "from then to" and confirmed the
concurrency tests then fail with a real database `Deadlock detected`; I restored it. An early version of
the persistence test passed vacuously (it silently used the in-memory test database), which I caught and fixed.

Manual restart check: `WALLET_API_KEYS=k ./mvnw spring-boot:run`, create an account and deposit, stop with
Ctrl-C, start again, `GET .../balance` returns the same balance.

## 7. What I built vs. what I skipped

**Built:** accounts, deposits, withdrawals, atomic transfers, balance, paginated ledger, idempotency keys
(atomic, race-safe, per client), pessimistic ordered locking + `@Version`, file-backed persistence with Flyway,
Postgres profile, API-key auth (constant-time, fail closed), request-id logging, Swagger UI, Dockerfile
(multi-stage, non-root, healthcheck), `docker-compose.yml`, GitHub Actions CI, Render blueprint.

**Skipped, on purpose:**
- **Rate limiting.** A correct per-key limiter (and one that works across several instances) is more code than it is worth here; it would sit in front of `ApiKeyAuthFilter` keyed by client id.
- **Per-account authorization.** Any valid API key can act on any account. Real wallets bind accounts to users.
- **Account lifecycle.** The `SUSPENDED` status is enforced on transfers, deposits and withdrawals but there is no endpoint to change it.
- **Real-Postgres tests in CI.** `./mvnw verify` (and CI) runs on H2 in PostgreSQL mode. I ran the key suites against real Postgres by hand (section 6), but that is not automated; a Testcontainers or service-container CI job is the first thing I would add.
- **Image size.** The Docker image is about 415 MB (the app jar is 63 MB). Layered jars or a trimmed `jlink` runtime would shrink it.
- **Multi-currency, fees, limits, reversals/refunds, webhooks, metrics beyond health.**

**Where I'd stop if time ran out:** the core (accounts, deposit, transfer, balance, the two required tests), then
persistence, then idempotency and the concurrency test. Those are the parts where a wallet can be wrong. Auth, history
and deployment are valuable but do not change whether the money is right.

## 8. One thing I'd change

**Idempotency records live forever, and they should expire.** Today every deposit, withdrawal and transfer
leaves an `idempotency_records` row that is never deleted, so the table grows without bound, and the unique index
grows with it. I would add an `expires_at` (about 24 hours, the window in which a client realistically retries), an
index on it, and a small scheduled job that deletes expired rows in batches. After expiry a replayed key is
treated as a new request, so the contract becomes "safe to retry within 24 hours" and the API docs must say
so. I did not build it because it needs a decision about the retry window and a scheduler (plus leader election
when running several instances) that deserve their own design, and the table size is irrelevant for a take-home
but not for production.

## 9. Configuration

| Variable | Required | Default | Purpose |
|---|---|---|---|
| `WALLET_API_KEYS` | **yes** | none (all `/api` calls rejected) | Comma-separated accepted API keys |
| `SPRING_PROFILES_ACTIVE` | no | none (H2 file DB) | Set to `postgres` for PostgreSQL |
| `DATABASE_URL` | with `postgres` profile | none | `postgres://user:pass@host:5432/db` or `jdbc:postgresql://host:5432/db` |
| `DB_USERNAME`, `DB_PASSWORD` | only with a `jdbc:` `DATABASE_URL` | empty | Database credentials |
| `WALLET_DB_PATH` | no | `./data/wallet` | Location of the H2 database file |
| `PORT` | no | `8080` | HTTP port (hosts like Render set it) |

`.env.example` contains placeholders only. `.env` is git-ignored. Deployment steps (GitHub, Render, generating
a key) are in [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).
