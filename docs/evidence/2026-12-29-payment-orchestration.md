# Evidence — Payment orchestration

- Date: 2026-12-29
- Operator: local agent run
- Git revision: working tree on `c7c324f`, not committed
- Scope: `case-studies/payment-orchestration`

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2
- Images: `postgres:18.7`, `apache/kafka:4.4.0`
- Spring Boot: 4.2.1

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f case-studies/payment-orchestration/pom.xml -B verify` first run | 0 | PASS, 10 tests. Finished 2026-12-29T14:39:50Z |
| `./mvnw -f case-studies/payment-orchestration/pom.xml -B verify -Pintegration` first run | 1 | FAIL. Concurrent capture returned 200 four times |
| `./mvnw -f case-studies/payment-orchestration/pom.xml -B verify -Pintegration` after capture conflict | 0 | PASS, Surefire 10, Failsafe 8. Finished 2026-12-29T14:41:13Z |
| Local Compose smoke on `127.0.0.1:8091` | 0 | PASS |
| Kafka pause drill | 0 | PASS |
| `scripts/load-payments.sh` | 0 | `measured_local_elapsed_seconds=0.760`, 5 creates |
| `./mvnw -f case-studies/payment-orchestration/pom.xml -B clean verify` | 0 | PASS, 10 tests. Finished 2026-12-29T14:43:59Z |
| `./mvnw -f case-studies/payment-orchestration/pom.xml -B verify -Pintegration` after clean | 1 | FAIL. Concurrent capture hit duplicate `provider_operations` key |
| `./mvnw -f case-studies/payment-orchestration/pom.xml -B verify -Pintegration` after provider upsert conflict handling | 0 | PASS, Surefire 10, Failsafe 8. Finished 2026-12-29T14:45:24Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite including payment orchestration 10. Finished 2026-12-29T14:46:48Z |
| Relative Markdown link check | 0 | 128 files, 607 links, 0 missing |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/payment-orchestration/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5441` and `KAFKA_HOST_PORT=9092`.

## Test summary

Unit and slice, Surefire:

- `PaymentApiWebTest`: 3
- `PaymentServiceTest`: 4
- `DomainRulesTest`: 3
- Total: 10, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `PaymentOrchestrationIT`: 8
- Total: 8, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 8

Categories:

- Negative: capture before authorization, invalid currency, invalid webhook signature, foreign owner, unauthenticated create
- Concurrent: four captures of one authorized payment; three refunds of 400 against captured 1000
- Retry: crash after Kafka send republishes and still authorizes once
- Isolation: merchant-b cannot read merchant-a's payment
- Idempotency: repeated create and duplicate webhook callback
- Ambiguity: timeout after accept stays `UNKNOWN` until reviewer reconcile
- Reorder: authorized callback after capture is ignored
- Rollback: injected failure before commit leaves no payment or outbox row

Fake provider effect counts are local fake-provider evidence. They are not real processor validation.

## Coverage

Unit-only after clean `jacoco.exec` at 2026-12-29T14:43:59Z:

- Domain lines 90/100 = 90.0%
- Domain branches 37/54 = 68.5%
- Module lines 400/853 = 46.9%
- Module branches 112/263 = 42.6%

After the passing integration run at 2026-12-29T14:45:24Z:

- Domain lines 90/100 = 90.0%
- Domain branches 38/54 = 70.4%
- Module lines 740/856 = 86.4%
- Module branches 150/265 = 56.6%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health and readiness `UP` on 8091
- Unauthenticated GET returned 401
- Create `smoke-payment-1` returned id `87cfb44e-e0ff-3fda-9999-e489645c4191` and `AUTHORIZED`
- Replay returned the same id and body
- `merchant-b` received 404
- Capture returned `CAPTURED`
- Partial refund of 400 left `CAPTURED` with `refundedMinor` 400
- Invalid currency returned 400
- Invalid webhook signature returned 401
- Reviewer reconciliation listed the synthetic payment
- OpenAPI listed payment, webhook, and reconcile routes

Kafka pause drill:

- Create `smoke-pause-1` returned id `e9ab4860-4950-329b-b3b5-1f125cefa656` and `AUTHORIZED`
- During the pause the payment stayed `AUTHORIZED`, readiness stayed `UP`, and unpublished events were 2
- After unpause unpublished events returned to 0 and inbox events rose from 4 to 6

Load script:

- `measured_local_elapsed_seconds=0.760`
- Five HTTP creates were issued
- These figures are local elapsed times only. They are not a capacity claim

## Status

- Overall: PASS for local unit, integration, and smoke
- Blockers: none after the capture conflict and provider upsert fixes
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL, one Kafka broker, and one local process were used. Payments are a deterministic fake. No card data or real money moved. PCI and regulatory boundaries are non-goals.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
