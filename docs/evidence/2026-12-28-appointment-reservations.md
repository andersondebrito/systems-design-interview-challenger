# Evidence — Appointment reservations

- Date: 2026-12-28
- Operator: local agent run
- Git revision: working tree on `7f8ce1c`, not committed
- Scope: `case-studies/appointment-reservations`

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
| `./mvnw -f case-studies/appointment-reservations/pom.xml -B verify` first compile | 1 | FAIL, `SecurityConfig` missing `SecurityFilterChain` import |
| `./mvnw -f case-studies/appointment-reservations/pom.xml -B verify` after the import | 1 | FAIL, 7 tests passed; domain line coverage 0.74 < 0.80 |
| `./mvnw -f case-studies/appointment-reservations/pom.xml -B verify` after domain tests | 0 | PASS, 8 tests. Finished 2026-12-28T19:12:02Z |
| `./mvnw -f case-studies/appointment-reservations/pom.xml -B verify -Pintegration` first run | 1 | FAIL, `parallelHoldsLeaveOneActiveHolder` error, SQL state 25P02 |
| `./mvnw -f case-studies/appointment-reservations/pom.xml -B verify -Pintegration` after `ON CONFLICT DO NOTHING` | 0 | PASS, Surefire 8, Failsafe 7. Finished around 2026-12-28T19:13Z |
| Local Compose smoke on `127.0.0.1:8082` | 0 | PASS |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite 27 + 12 + 8. Finished 2026-12-28T19:14:56Z |
| `./mvnw -f case-studies/appointment-reservations/pom.xml -B verify` after clock tests | 0 | PASS, 10 tests. Finished 2026-12-28T19:16:36Z |
| `./mvnw -f case-studies/appointment-reservations/pom.xml -B verify -Pintegration` after clock tests | 0 | PASS, Surefire 10, Failsafe 7. Finished 2026-12-28T19:17:07Z |
| `./mvnw -B verify` after clock tests | 0 | PASS, reactor unit suite 27 + 12 + 10. Finished 2026-12-28T19:17:38Z |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/appointment-reservations/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

The first integration run inserted a hold, hit the partial unique index, and left the PostgreSQL transaction aborted. The next idempotency insert failed with SQL state `25P02`. Hold insert and inbox insert now use `ON CONFLICT DO NOTHING`.

The first clock-test compile failed because `UnitOfWork` is a generic functional interface and a lambda was not a valid target. The test now uses an anonymous `UnitOfWork`.

## Test summary

Unit and slice, Surefire, after the clock tests:

- `ReservationApiWebTest`: 4
- `ReservationServiceClockTest`: 2
- `DomainRulesTest`: 4
- Total: 10, failures 0, errors 0, skipped 0

Integration, Failsafe, after the clock tests:

- `AppointmentReservationsIT`: 7
- Total: 7, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 7
- Elapsed: 15.63 s

Categories covered by those runs:

- Negative: missing auth, missing `Idempotency-Key`, foreign owner, illegal transitions, expired confirm
- Clock: hold expiry computed from the injected clock; confirm after TTL stores 409 and expires the hold
- Concurrent: 8 parallel holds on one slot leave 1 created and 7 conflicts
- Idempotency: same key replays the stored body; changed payload returns 409
- Rollback: injected failure before commit leaves 0 reservations and 0 outbox rows
- Expiry: confirmed reservation stays confirmed after `expires_at` is moved into the past
- Race: expiry versus confirm of an already-due hold leaves `EXPIRED`
- Kafka: duplicate events do not repeat the projection; crash after publish before mark republishes the same event ID
- Isolation: two synthetic clients hold different slots; OpenAPI publishes the reservation paths

`AppointmentReservationsIT.parallelHoldsLeaveOneActiveHolder` sent 8 concurrent holds of slot `33333333-...`. The passing run recorded 1 create and 7 conflicts, and one active row.

## Coverage

Unit-only, after deleting `target/jacoco.exec` and running module `verify` at 2026-12-28T19:16:36Z:

- Domain line coverage: 70 / 75 = 93.3%
- Domain branch coverage: 51 / 74 = 68.9%
- Module line coverage: 210 / 536 = 39.2%
- Module branch coverage: 85 / 189 = 45.0%

After the later integration verify, which includes unit and Failsafe execution:

- Domain line coverage: 70 / 75 = 93.3%
- Domain branch coverage: 51 / 74 = 68.9%
- Module line coverage: 468 / 536 = 87.3%
- Module branch coverage: 117 / 189 = 61.9%

The JaCoCo domain line check passed. No package was excluded to pass. Unit module coverage is lower because JDBC and Kafka adapters are exercised by the integration tests.

## Smoke

Compose published PostgreSQL on `127.0.0.1:5433` because host port 5432 was occupied. Kafka published `127.0.0.1:9092`. The app bound to `127.0.0.1:8082`.

- `GET /actuator/health` returned `UP`
- `client-a` hold of slot `11111111-1111-1111-1111-111111111111` returned `201` and `HELD`, id `f2afa2fd-78be-4a6e-bd09-473e36d6379f`
- Replay of the same key returned `201` and `Idempotent-Replay: true`
- `client-b` hold of the same slot returned `409`
- `client-b` hold of slot `22222222-...` returned `201`
- Confirm of the first reservation returned `CONFIRMED`, version 1
- After `docker pause` of Kafka, a hold of slot `33333333-...` returned `201` and unpublished outbox count was 3
- After unpause, unpublished count became 0
- Projections showed `CONFIRMED`, `HELD`, `HELD`, and `AVAILABLE`
- OpenAPI listed `/api/v1/slots`, `/api/v1/reservations`, `/api/v1/reservations/{id}`, `/api/v1/reservations/{id}/confirm`, and `/api/v1/reservations/{id}/cancel`

The smoke ran before the clock-test addition. Runtime source did not change after that smoke. The app and Compose were stopped afterward. The Compose volume `appointment-reservations_appointment_reservations_pg` may remain.

No p95 or p99 was measured. No load script claimed throughput.

Relative Markdown links after the index updates: 82 files, 348 links, 0 missing.

## Status

- Overall: PASS for local unit, integration, smoke, and two-client demonstration
- Blockers: none for those commands
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One process, one PostgreSQL, and one Kafka broker were used. No payment, waitlist, or calendar sync.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
