# Evidence — Notification platform

- Date: 2026-12-28
- Operator: local agent run
- Git revision: working tree on `7f8ce1c`, not committed
- Scope: `case-studies/notification-platform`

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
| `./mvnw -f case-studies/notification-platform/pom.xml -B verify` first compile | 1 | FAIL, `statusOf` was package-private |
| `./mvnw -f case-studies/notification-platform/pom.xml -B verify` after the visibility fix | 0 | PASS, 10 tests. Finished 2026-12-28T19:30:12Z |
| `./mvnw -f case-studies/notification-platform/pom.xml -B verify -Pintegration` first run | 1 | FAIL, inbox count expected 1 but was 2 because delivery also wrote `notification.sent` |
| `./mvnw -f case-studies/notification-platform/pom.xml -B verify -Pintegration` after the inbox assertion | 0 | PASS, Surefire 10, Failsafe 7. Finished around 2026-12-28T19:31Z |
| Local Compose smoke first start | 1 | FAIL, leftover `POSTGRES_USER=reservations` and later leftover `APP_PORT=8082` |
| Local Compose smoke on `127.0.0.1:8083` | 0 | PASS |
| `./mvnw -f case-studies/notification-platform/pom.xml -B verify` after smoke, clean JaCoCo | 0 | PASS, 10 tests. Finished 2026-12-28T19:32:10Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite 27 + 12 + 10 + 10. Finished 2026-12-28T19:33:04Z |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/notification-platform/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

The first smoke connected as `reservations` because the shell still held that user from an earlier module. The next start bound to 8082 because `APP_PORT` was still 8082. The passing smoke set `POSTGRES_USER=notifications`, `POSTGRES_DB=notification_platform`, and `APP_PORT=8083`.

## Test summary

Unit and slice, Surefire:

- `NotificationApiWebTest`: 4
- `FakeProviderAndRetryTest`: 2
- `DomainRulesTest`: 4
- Total: 10, failures 0, errors 0, skipped 0

Integration, Failsafe, after the inbox assertion:

- `NotificationPlatformIT`: 7
- Total: 7, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 7
- Elapsed: 12.77 s

Categories covered by those runs:

- Negative: missing auth, missing `Idempotency-Key`, invalid recipient, invalid template, opt-out, foreign owner, client retry forbidden
- Templates and fake provider idempotency
- Transient retry until max attempts, permanent failure, operator retry audit
- Timeout after accept with EMAIL idempotency: one delivery
- SMS timeout without idempotency: `UNKNOWN` and no second delivery
- Kafka outbox publish, crash after publish before mark, duplicate event inbox
- Two synthetic clients

## Coverage

Unit-only, after deleting `target/jacoco.exec` and running module `verify` at 2026-12-28T19:32:10Z:

- Domain line coverage: 145 / 163 = 89.0%
- Domain branch coverage: 109 / 189 = 57.7%
- Module line coverage: 247 / 837 = 29.5%
- Module branch coverage: 162 / 364 = 44.5%

After the later integration verify, which includes unit and Failsafe execution:

- Domain line coverage: 149 / 163 = 91.4%
- Domain branch coverage: 114 / 189 = 60.3%
- Module line coverage: 699 / 837 = 83.5%
- Module branch coverage: 231 / 364 = 63.5%

The JaCoCo domain line check passed. No package was excluded to pass.

## Smoke

Compose published PostgreSQL on `127.0.0.1:5434` because host port 5432 was occupied. Kafka published `127.0.0.1:9092`. The app bound to `127.0.0.1:8083`.

- `GET /actuator/health` returned `UP`
- `client-a` accept returned `202` and `PENDING`, id `fdc20081-b74f-41c7-a512-637c44310271`
- Replay of the same key returned `202` and `Idempotent-Replay: true`
- The same notification reached `SENT`
- `client-b` read of that notification returned `403`
- `client-b` accept for `user-b@example.test` returned `202`
- Operator backlog showed `SENT: 2`, unpublished 0, dead letters 0
- OpenAPI listed the notification and ops paths
- After `docker pause` of Kafka, accept returned `202` and unpublished count was 1
- After unpause, unpublished count became 0 and the notification reached `SENT`
- Final backlog showed `SENT: 3`

The app and Compose were stopped afterward. The Compose volume `notification-platform_notification_platform_pg` may remain.

No p95 or p99 was measured. No load script claimed throughput.

Relative Markdown links after the index updates: 87 files, 377 links, 0 missing.

## Status

- Overall: PASS for local unit, integration, and smoke
- Blockers: none for those commands
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. Providers are in-process fakes. One process, one PostgreSQL, and one Kafka broker were used.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
