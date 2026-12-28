# Evidence — Private messaging

- Date: 2026-12-28
- Operator: local agent run
- Git revision: working tree on `6d7af53`, not committed
- Scope: `case-studies/private-messaging`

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
| `./mvnw -f case-studies/private-messaging/pom.xml -B verify` first run | 1 | FAIL, `invalidSendIsRejected` expected 400 but got 201. Tests run 8, failures 1. Finished 2026-12-28T19:52:27Z |
| `./mvnw -f case-studies/private-messaging/pom.xml -B verify` after the web-test stub | 1 | FAIL, 8 tests passed, JaCoCo domain line coverage 0.68 < 0.80. Finished 2026-12-28T19:52:38Z |
| `./mvnw -f case-studies/private-messaging/pom.xml -B verify` after domain coverage tests | 0 | PASS, 9 tests. Finished 2026-12-28T19:53:03Z |
| `./mvnw -f case-studies/private-messaging/pom.xml -B verify -Pintegration` first run | 1 | FAIL, injected rollback surfaced as an unhandled servlet error. Failsafe 8, errors 1. Finished 2026-12-28T19:53:40Z |
| `./mvnw -f case-studies/private-messaging/pom.xml -B verify -Pintegration` after the 500 handler | 0 | PASS, Surefire 9, Failsafe 8. Finished 2026-12-28T19:54:16Z |
| `./mvnw -f case-studies/private-messaging/pom.xml -B verify -Pintegration` after the concurrent-insert pagination assertion | 0 | PASS, Surefire 9, Failsafe 8. Finished 2026-12-28T19:56:01Z |
| Local Compose smoke on `127.0.0.1:8086` | 0 | PASS |
| Kafka pause drill | 0 | PASS |
| `./mvnw -f case-studies/private-messaging/pom.xml -B verify` after smoke, clean JaCoCo | 0 | PASS, 9 tests. Finished 2026-12-28T19:57:21Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite 27 + 12 + 10 + 10 + 11 + 9. Finished 2026-12-28T19:58:06Z |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/private-messaging/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5436` and `KAFKA_HOST_PORT=9093`.

## Test summary

Unit and slice, Surefire:

- `MessageApiWebTest`: 4
- `DomainRulesTest`: 5
- Total: 9, failures 0, errors 0, skipped 0

Integration, Failsafe, after the 500 handler and pagination assertion:

- `PrivateMessagingIT`: 8
- Total: 8, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 8
- Elapsed on the last passing integration run: 21.36 s

Categories:

- Negative: unauthenticated create, invalid client message id, non-member history and send, reused client id with different text
- Concurrent: two members send in the same conversation and receive sequences 1 and 2
- Retry: duplicate `clientMessageId` returns the original message
- Isolation: `client-c` receives 404
- Pagination: keyset walk has no gaps or duplicates; a newer insert during the walk does not appear on older pages
- Rollback: injected failure after sequence allocation leaves the next sequence at 1
- Kafka: persist then project; duplicate projection and replay stay idempotent
- Read receipt: watermark does not regress

## Coverage

Unit-only after clean `jacoco.exec` at 2026-12-28T19:57:21Z:

- Domain lines 70/72 = 97.2%
- Domain branches 39/46 = 84.8%
- Module lines 135/506 = 26.7%
- Module branches 64/153 = 41.8%

After the passing integration run at 2026-12-28T19:56:01Z:

- Domain lines 71/72 = 98.6%
- Domain branches 40/46 = 87.0%
- Module lines 475/506 = 93.9%
- Module branches 113/153 = 73.9%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health and readiness `UP` on 8086
- Create conversation `693425c0-9540-42ba-8166-b04281e5eed5` for `client-a` and `client-b`
- Replay create from `client-b` returned the same id
- Send `client-msg-1` returned 201 `PERSISTED`, then history showed `DELIVERED`
- Duplicate retry returned the same message id
- Changed text with the same client id returned 409
- `client-c` history returned 404 `Conversation not found`
- Read receipt advanced to 1 and a second receipt stayed 1
- History after the receipt showed `READ`
- Oversized text returned 400
- Unauthenticated create returned 401
- OpenAPI listed the three conversation paths
- Pagination `limit=2` returned sequences 5 and 4 with `nextBefore=4`, then 3 and 2
- Application logs did not contain `hello from a` or `during pause`

## Status

- Overall: PASS for local unit, integration, and smoke
- Blockers: none for those commands
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL, one Kafka broker, and one local process were used. Retention purge is documented and not implemented. WebSocket and SSE are not implemented. This module does not provide end-to-end encryption. No p95/p99 was measured.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
- Relative Markdown links after the index updates: 98 files, 440 links, 0 missing
