# Evidence — Financial ledger

- Date: 2026-12-29
- Operator: local agent run
- Git revision: working tree on `a58e8ff`, not committed
- Scope: `case-studies/financial-ledger`

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2
- Images: `postgres:18.7`
- Spring Boot: 4.2.1

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f case-studies/financial-ledger/pom.xml -B verify` first run after IT helper rename | 0 | PASS, 6 tests. Finished 2026-12-29T14:54:00Z |
| `./mvnw -f case-studies/financial-ledger/pom.xml -B verify -Pintegration` first run | 0 | PASS, Surefire 6, Failsafe 9. Finished 2026-12-29T14:55:07Z |
| Local Compose smoke on `127.0.0.1:8092` | 0 | PASS |
| PostgreSQL pause drill | 0 | PASS |
| `scripts/backup-restore-drill.sh` | 0 | PASS, 4 journals and `cash-a` 990 matched after restore |
| `scripts/load-journals.sh` | 0 | `measured_local_elapsed_seconds=0.747`, 6 posts |
| `./mvnw -f case-studies/financial-ledger/pom.xml -B clean verify` | 0 | PASS, 6 tests. Finished 2026-12-29T14:57:49Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite including financial ledger 6. Finished 2026-12-29T14:59:22Z |
| `./mvnw -f case-studies/financial-ledger/pom.xml -B verify -Pintegration` after clean | 0 | PASS, Surefire 6, Failsafe 9. Finished 2026-12-29T14:59:52Z |
| Relative Markdown link check | 0 | 131 files, 639 links, 0 missing |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/financial-ledger/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5442`.

An earlier `./mvnw -f case-studies/financial-ledger/pom.xml -B verify` failed at test compile because the IT helper `post` collided with MockMvc `post`. The helper was renamed to `postJournal`. That compile failure is not a passed test.

## Test summary

Unit and slice, Surefire:

- `LedgerApiWebTest`: 3
- `DomainRulesTest`: 3
- Total: 6, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `FinancialLedgerIT`: 9
- Total: 9, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 9

Categories:

- Negative: unbalanced journal, amount bounds, currency mismatch, insufficient cash, missing idempotency key, unauthenticated post
- Concurrent: eight transfers between `cash-a` and `cash-b` conserve the combined balance
- Retry: repeated idempotency key replays the stored body
- Isolation: `owner-b` cannot read `cash-a`
- Idempotency: duplicate source id and reused key with a different payload return conflict
- Reversal: compensating journal posts once; a second reverse returns conflict
- Reconciliation: a deliberate `account_balances` mismatch is reported, then restored
- Immutability: delete of journals and update of entries fail
- Rollback: injected failure before commit leaves no journal
- Keyset: two pages of account entries do not repeat the first entry id
- Database invariant: a deferred trigger rejects a single unbalanced entry insert

## Coverage

Unit-only after clean `jacoco.exec` at 2026-12-29T14:57:49Z:

- Domain lines 77/92 = 83.7%
- Domain branches 34/52 = 65.4%
- Module lines 136/469 = 29.0%
- Module branches 46/136 = 33.8%

After the passing integration run at 2026-12-29T14:59:52Z:

- Domain lines 83/92 = 90.2%
- Domain branches 36/52 = 69.2%
- Module lines 436/469 = 93.0%
- Module branches 93/136 = 68.4%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health and readiness `UP` on 8092
- Unauthenticated GET returned 401
- Fund `source-fund-1` returned id `d3cb0308-6ab2-4c6f-8215-48a40a671d7c`
- Replay returned the same body
- Transfer `source-xfer-1` returned id `d0d416e7-6c83-4eef-a852-898d375f76be`
- After the transfer, `cash-a` was 750 and `cash-b` was 250
- `owner-b` received 404 for `cash-a`
- Unbalanced journal returned 400
- Reverse returned 201 with `reversesJournalId` `d0d416e7-6c83-4eef-a852-898d375f76be`
- Second reverse returned 409
- After reverse, `cash-a` was 1000 and `cash-b` was 0
- Owner ops reconciliation returned 403
- Auditor reconciliation listed 5 accounts, all matched
- OpenAPI listed journal, reverse, balance, entries, and reconciliation routes

PostgreSQL pause drill:

- During pause, readiness returned 503 `DOWN`
- Journal post during pause returned 500
- `source-pause-1` was absent after unpause
- After unpause, readiness returned 200 `UP` and `source-after-1` posted with 201

Backup and restore drill:

- Source and restore journal counts were 4
- Source and restore `cash-a` balances were 990
- Restore database was dropped after the comparison

Load script:

- `measured_local_elapsed_seconds=0.747`
- Six HTTP posts were issued
- Diagnostics after the load: 10 journals, 20 entries, 0 mismatches
- These figures are local elapsed times only. They are not a capacity claim

## Status

- Overall: PASS for local unit, integration, smoke, pause drill, and backup restore
- Blockers: none after the IT helper rename
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL and one local process were used. Amounts are synthetic. This is not a financial product and not compliance evidence.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
