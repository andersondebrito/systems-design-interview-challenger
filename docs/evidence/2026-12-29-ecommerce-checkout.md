# Evidence — E-commerce checkout

- Date: 2026-12-29
- Operator: local agent run
- Git revision: working tree on `b1a2478`, not committed
- Scope: `case-studies/ecommerce-checkout`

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
| `./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify` first run | 1 | FAIL. Domain line coverage 0.69 |
| `./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify` after domain tests | 0 | PASS, 10 tests. Finished 2026-12-29T14:20:13Z |
| `./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify -Pintegration` | 0 | PASS, Surefire 10, Failsafe 8. Finished 2026-12-29T14:20:49Z |
| Local Compose smoke on `127.0.0.1:8090` | 0 | PASS |
| Kafka pause drill | 0 | PASS |
| `scripts/load-checkout.sh` | 0 | `measured_local_elapsed_seconds=0.607`, 5 creates |
| `./mvnw -f case-studies/ecommerce-checkout/pom.xml -B clean verify` | 0 | PASS, 10 tests. Finished 2026-12-29T14:22:26Z |
| `./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify -Pintegration` after clean | 0 | PASS, Surefire 10, Failsafe 8. Finished 2026-12-29T14:23:01Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite including e-commerce checkout 10. Finished 2026-12-29T14:24:19Z |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/ecommerce-checkout/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5440` and `KAFKA_HOST_PORT=9092`.

## Test summary

Unit and slice, Surefire:

- `CheckoutApiWebTest`: 5
- `DomainRulesTest`: 5
- Total: 10, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `EcommerceCheckoutIT`: 8
- Total: 8, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 8

Categories:

- Negative: tampered price, insufficient stock, declined payment, foreign owner, unauthenticated create
- Concurrent: four checkouts against two remaining pens
- Retry: crash after Kafka send republishes and still captures once
- Isolation: buyer-b cannot read buyer-a's checkout
- Idempotency: repeated create and duplicate inbox event
- Compensation: declined payment releases inventory
- Ambiguity: timeout after accept stays `RECONCILIATION_REQUIRED` until operator `MARK_PAID`
- Rollback: injected failure before commit leaves no checkout or outbox row

## Coverage

Unit-only after clean `jacoco.exec` at 2026-12-29T14:22:26Z:

- Domain lines 93/98 = 94.9%
- Domain branches 33/48 = 68.8%
- Module lines 178/922 = 19.3%
- Module branches 58/293 = 19.8%

After the passing integration run at 2026-12-29T14:23:01Z:

- Domain lines 94/98 = 95.9%
- Domain branches 38/48 = 79.2%
- Module lines 780/922 = 84.6%
- Module branches 184/293 = 62.8%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health and readiness `UP` on 8090
- Unauthenticated GET returned 401
- Create `smoke-checkout-1` returned id `ccc335f7-f9c2-4c10-9f5f-ffa581555a8e` and `NEW`
- Replay returned the same id with `Idempotent-Replay: true`
- Poll reached `COMPLETED`
- `buyer-b` received 404
- Tampered total returned 400
- Diagnostics after the first checkout: unpublished 0, captured 1, penAvailable 1
- OpenAPI listed checkout and ops routes

Kafka pause drill:

- Create `smoke-pause-1` returned id `b294acae-d7c4-4e4e-8c6a-97e90021d24c` and `NEW`
- During the pause the checkout stayed `NEW` and readiness stayed `UP`
- After unpause the checkout reached `COMPLETED`

Load script:

- `measured_local_elapsed_seconds=0.607`
- Five HTTP creates were issued against `sku-mug`
- After drain: 6 `COMPLETED`, 1 `FAILED`, 6 captured payments, mug available 0 reserved 5
- The failed checkout is consistent with mug stock 5 after the pause checkout reserved one unit
- These figures are local elapsed times only. They are not a capacity claim

## Follow-up — concurrent charge duplicate key

A later local run hit `EcommerceCheckoutIT.outboxRollbackAndCrashAfterSendStaySafe` with `DuplicateKeyException` on `payment.intents`. Kafka delivery and the test drain can charge the same stable intent at the same time. `SELECT ... FOR UPDATE` does not lock a missing row, so both transactions inserted.

The fake provider now inserts with `ON CONFLICT (intent_id) DO NOTHING` and re-reads the stored status. Inventory reserve rechecks the reservation after locking item rows and inserts with `ON CONFLICT (reservation_id) DO NOTHING`.

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify` after the upsert fix | 0 | PASS, 10 tests. Finished 2026-12-29T15:02:40Z |
| `./mvnw -f case-studies/ecommerce-checkout/pom.xml -B clean verify -Pintegration` | 0 | PASS, Surefire 10, Failsafe 9. Finished 2026-12-29T15:03:12Z |
| `./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify -Pintegration` repeat | 0 | PASS, Surefire 10, Failsafe 9. Finished 2026-12-29T15:03:47Z |

- `EcommerceCheckoutIT`: 9, including `concurrentChargeOfSameIntentCapturesOnce`
- `failsafe-summary.xml`: completed 9

## Status

- Overall: PASS for local unit, integration, and smoke
- Blockers: none after the domain coverage tests and the concurrent charge upsert fix
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL, one Kafka broker, and one local process were used. Payments are a deterministic fake. No real money moved.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
