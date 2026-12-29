# Evidence — Event ingestion analytics

- Date: 2026-12-29
- Operator: local agent run
- Git revision: working tree on `6a2532e`, not committed
- Scope: `case-studies/event-ingestion-analytics`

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
| `./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B verify` | 0 | PASS, 11 tests. Finished 2026-12-29T18:22:39Z |
| `./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B verify -Pintegration` first run | 1 | FAIL, Failsafe 11 tests, 1 error. Finished during the 18:23Z run |
| `./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B verify -Pintegration` after poison-event handling fix | 0 | PASS, Surefire 11, Failsafe 11. Finished 2026-12-29T18:24:02Z |
| `./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B verify` after the poison fix | 0 | PASS, 11 tests. Finished 2026-12-29T18:24:18Z |
| Local Compose smoke on `127.0.0.1:8095` | 0 | PASS |
| Kafka stop drill | 0 | PASS |
| `scripts/load-events.sh` | 0 | `measured_local_elapsed_seconds=3.415` |
| `./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B clean verify` | 0 | PASS, 11 tests. Finished 2026-12-29T18:26:08Z |
| `./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B verify -Pintegration` after clean | 0 | PASS, Surefire 11, Failsafe 11. Finished 2026-12-29T18:26:41Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite including event ingestion analytics 11. Finished 2026-12-29T18:28:16Z |
| Relative Markdown link check | 0 | 152 files, 759 links, 0 missing |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5445` and `KAFKA_HOST_PORT=9096`.

The first integration run failed `poisonEventIsDeadLettered`: Jackson 3 threw `tools.jackson.core.exc.StreamReadException`, and the consumer treated that parse failure as retryable instead of a poison event. The consumer now dead-letters Jackson parse failures. That first run is not a passed test.

## Test summary

Unit and slice, Surefire:

- `AnalyticsApiWebTest`: 4
- `WindowRulesTest`: 4
- `DomainRulesTest`: 3
- Total: 11, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `EventIngestionAnalyticsIT`: 11
- Total: 11, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 11

Categories:

- Negative: unauthenticated accept, reader ingest denied, PII field rejected, foreign tenant rejected, oversized query window in domain tests
- Concurrent: eight duplicate accepts of the same event id leave one accepted row and one outbox row
- Retry: replay of the same Kafka payload does not increment; duplicate after restart does not increment
- Isolation: south reader sees no north windows; north producer cannot claim `tenant-south`
- Windows: out-of-order within lateness updates the earlier window; beyond lateness is quarantined; timestamps at window boundaries land in adjacent UTC minutes
- Crash: rollback before ack leaves no inbox or aggregate; crash after commit before ack does not double count
- Poison: invalid JSON is dead-lettered and does not increment aggregates
- Broker: integration tests publish through the outbox relay and read real Kafka records before aggregation

## Coverage

Unit-only after `clean verify` at 2026-12-29T18:26:08Z:

- Domain lines 96/108 = 88.9%
- Domain branches 64/92 = 69.6%
- Module lines 197/662 = 29.8%
- Module branches 113/275 = 41.1%

After the passing integration run at 2026-12-29T18:26:41Z:

- Domain lines 96/108 = 88.9%
- Domain branches 64/92 = 69.6%
- Module lines 513/662 = 77.5%
- Module branches 167/275 = 60.7%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health and readiness `UP` on 8095
- Accept of `aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa` returned 202
- North metrics showed one `CLICK` in window `2026-12-29T18:25:00Z`
- South metrics returned an empty window list
- OpenAPI listed events, metrics, diagnostics, recompute, and retention
- Diagnostics after smoke: unpublished 0, inboxRows 1

Kafka stop drill:

- Accept of `bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb` returned 202 while Kafka was stopped
- Diagnostics during the outage: unpublished 1, inboxRows 1
- After Kafka returned: unpublished 0, inboxRows 2
- North `PAGE_VIEW` metrics showed count 1

Load script:

- `measured_local_elapsed_seconds=3.415`
- 30 events were posted
- Diagnostics after the script: unpublished 0, inboxRows 32
- North windows in the current minute: CLICK 11, PAGE_VIEW 11, PURCHASE 10
- These figures are local elapsed times and lag snapshots only. They are not a capacity claim

## Status

- Overall: PASS for local unit, integration, smoke, and Kafka stop drill
- Blockers: none after the poison-event handling fix
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL, one Kafka broker, and one local process were used. Events are synthetic. This is not a production analytics pipeline and does not claim exactly-once delivery.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
