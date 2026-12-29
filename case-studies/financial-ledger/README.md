# Financial ledger

Canonical case study for an educational immutable double-entry ledger. Chapters: 48 primary, then 14, 15, and 19. Labs L07 and L11 are educational models. They do not prove this service's PostgreSQL schemas, locking, or keyset reads.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a modular monolith. Amounts are synthetic integer minor units. There is no real money, no GAAP presentation, and no compliance claim.

## What it does

- `POST /api/v1/journals` posts a balanced journal. `Idempotency-Key` is required.
- `POST /api/v1/journals/{id}/reverse` posts one compensating journal. `Idempotency-Key` is required.
- `GET /api/v1/accounts/{id}/balance` returns the projected balance for an account the caller may read.
- `GET /api/v1/accounts/{id}/entries?cursor=&limit=` returns keyset pages of posted entries.
- `GET /api/v1/ops/reconciliation` compares each projection to `SUM(journal_entries.amount_minor)`.
- `GET /api/v1/ops/diagnostics` returns journal count, entry count, and mismatch count.

Sign convention: a positive amount increases the stored account balance. A negative amount decreases it. A transfer of 100 from `cash-a` to `cash-b` is `cash-a -100` and `cash-b +100`. The signed entries of one journal must sum to zero.

A journal has 2 to 8 entries. An account appears at most once. Each amount is a non-zero integer from -1,000,000 to 1,000,000. Currencies are `USD` and `EUR`. Every account in the journal must use the journal currency. The posting actor must own every account. A foreign account returns `404`.

`CASH` accounts cannot go negative. `EQUITY` accounts may go negative so a synthetic source can fund cash. Posted journals, entries, and audit rows are immutable. Correction is a reversal journal whose source id is `reversal:{journalId}`. A journal can be reversed once. A reversal cannot be reversed.

Source ids are unique. Idempotency is keyed by principal, action (`POST` or `REVERSE`), and key, plus a payload hash. The same key with a different payload returns `409`.

Seeded accounts, all starting at zero:

| Account | Owner | Currency | Type |
| --- | --- | --- | --- |
| `cash-a` | `owner-a` | USD | CASH |
| `cash-b` | `owner-a` | USD | CASH |
| `equity-a` | `owner-a` | USD | EQUITY |
| `cash-c` | `owner-b` | USD | CASH |
| `eur-a` | `owner-a` | EUR | CASH |

Owners may read their own accounts. The auditor may read any account and the ops routes. Owners cannot open ops routes.

The service locks `account_balances` rows in sorted account-id order, inserts the journal and entries, and updates the balance projection in the same transaction. A deferred PostgreSQL constraint trigger rejects a journal whose entries are fewer than two or whose signed sum is not zero. Triggers reject update or delete of journals, entries, and the audit log.

There is no Kafka topic and no outbox. The durable record is the journal, the entries, and the audit log. This module does not claim event delivery.

Accounting standards, tax, custody, and regulatory licensing are non-goals. This module is not a financial product and is not compliance advice.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/financial-ledger
export POSTGRES_HOST_PORT=5442
docker compose up -d
export POSTGRES_PORT=5442
export POSTGRES_PASSWORD=ledger-local-only
export LEDGER_OWNER_A_PASSWORD=replace-local-owner-a
export LEDGER_OWNER_B_PASSWORD=replace-local-owner-b
export LEDGER_AUDITOR_PASSWORD=replace-local-auditor
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8092`. It refuses to start if a synthetic password is blank. Host port 5432 was already in use on the verification machine, so the smoke used 5442.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

Fund `cash-a` from equity, then transfer to `cash-b`:

```bash
curl -sS -u owner-a:replace-local-owner-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-fund-1' \
  -d '{"sourceId":"source-fund-1","currency":"USD","entries":[{"accountId":"equity-a","amountMinor":-1000},{"accountId":"cash-a","amountMinor":1000}]}' \
  http://127.0.0.1:8092/api/v1/journals

curl -sS -u owner-a:replace-local-owner-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-xfer-1' \
  -d '{"sourceId":"source-xfer-1","currency":"USD","entries":[{"accountId":"cash-a","amountMinor":-250},{"accountId":"cash-b","amountMinor":250}]}' \
  http://127.0.0.1:8092/api/v1/journals
```

Retry the same key to replay the stored response. Then read the balance and reverse:

```bash
curl -sS -u owner-a:replace-local-owner-a \
  http://127.0.0.1:8092/api/v1/accounts/cash-a/balance

curl -sS -u owner-a:replace-local-owner-a \
  -H 'Idempotency-Key: smoke-rev-1' \
  -X POST http://127.0.0.1:8092/api/v1/journals/{id}/reverse
```

Auditor reconciliation:

```bash
curl -sS -u auditor:replace-local-auditor \
  http://127.0.0.1:8092/api/v1/ops/reconciliation
```

## Failure drill

Pause PostgreSQL after Compose is healthy. A journal post should fail and readiness should leave `UP`. After unpause, a new post succeeds. See [docs/failure-drill.md](docs/failure-drill.md).

Backup and restore on the disposable Compose database: [docs/backup-restore-drill.md](docs/backup-restore-drill.md).

## Tests

```bash
./mvnw -f case-studies/financial-ledger/pom.xml -B verify
./mvnw -f case-studies/financial-ledger/pom.xml -B verify -Pintegration
```

Integration tests start a real PostgreSQL 18.7 container. They do not mock the database.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 20 journal posts per second at peak
- post p99 under 200 ms on one local process
- one PostgreSQL and one application process

Limits:

- Synthetic USD and EUR only. No conversion.
- Integer minor units only. No float.
- Educational sign convention, not a chart-of-accounts presentation.
- A raw SQL insert of a journal with no entries is outside the application path. The deferred trigger runs when an entry is inserted.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Owner -->|HTTP basic| API[Ledger API]
  Auditor -->|HTTP basic| API
  API --> PG[(PostgreSQL journals, entries, balances, audit)]
```

```mermaid
sequenceDiagram
  participant Owner
  participant API
  participant PG as PostgreSQL
  Owner->>API: POST /api/v1/journals
  API->>PG: lock balances in account-id order
  API->>PG: insert journal, entries, projection, audit
  PG-->>API: deferred sum-zero check
  API-->>Owner: 201 journal
```

```mermaid
sequenceDiagram
  participant Owner
  participant API
  participant PG as PostgreSQL
  Owner->>API: POST /api/v1/journals/{id}/reverse
  API->>PG: unique reversal plus negated entries
  API-->>Owner: 201 compensating journal
  Owner->>API: reverse again with a new key
  API-->>Owner: 409 already reversed
```
