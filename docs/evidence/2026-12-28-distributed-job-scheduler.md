# Evidence — Distributed job scheduler

- Date: 2026-12-28
- Operator: local agent run
- Git revision: working tree on `9bd5592`, not committed
- Scope: `case-studies/distributed-job-scheduler`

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
| `./mvnw -f case-studies/distributed-job-scheduler/pom.xml -B verify` | 0 | PASS, 11 tests. Finished 2026-12-28T19:44:20Z |
| `./mvnw -f case-studies/distributed-job-scheduler/pom.xml -B verify -Pintegration` first run | 1 | FAIL, Instant bind errors and crash treated as retry. Tests run 7, failures 1, errors 2 |
| `./mvnw -f case-studies/distributed-job-scheduler/pom.xml -B verify -Pintegration` after the Instant and crash fixes | 0 | PASS, Surefire 11, Failsafe 7. Finished 2026-12-28T19:45:08Z |
| Local Compose smoke on `127.0.0.1:8084` and second worker `8085` | 0 | PASS |
| PostgreSQL pause drill | 0 | PASS after a first pause attempt without curl timeouts |
| `./mvnw -f case-studies/distributed-job-scheduler/pom.xml -B verify` after smoke, clean JaCoCo | 0 | PASS, 11 tests. Finished 2026-12-28T19:47:54Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite 27 + 12 + 10 + 10 + 11. Finished 2026-12-28T19:49:03Z |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/distributed-job-scheduler/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5435`.

## Test summary

Unit and slice, Surefire:

- `JobApiWebTest`: 4
- `WorkerClockTest`: 3
- `DomainRulesTest`: 4
- Total: 11, failures 0, errors 0, skipped 0

Integration, Failsafe, after the Instant and crash fixes:

- `DistributedJobSchedulerIT`: 7
- Total: 7, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 7
- Elapsed: 9.445 s

Categories:

- Negative: invalid job type, missing idempotency key, unauthenticated create, cross-owner read
- Concurrent: two workers claim the same occurrence
- Retry: transient failure then success with injected clock
- Isolation: foreign owner `403`; stale worker rejected by the sink
- Restart: pending run claimed after a new worker instance
- Interruption: effect written, completion skipped, recovery without a second effect

## Coverage

Unit-only after clean `jacoco.exec` at 2026-12-28T19:47:54Z:

- Domain lines 172/212 = 81.1%
- Domain branches 105/188 = 55.9%
- Module lines 441/807 = 54.6%
- Module branches 165/316 = 52.2%

After the passing integration run:

- Domain lines 173/212 = 81.6%
- Domain branches 106/188 = 56.4%
- Module lines 667/807 = 82.7%
- Module branches 179/316 = 56.6%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health `UP` on 8084 and 8085
- Create job `dcf95825-c542-474b-b118-566739f24d9d` returned 201 `ACTIVE`; run `3b4674da-edfd-43b0-9f72-c628627270d4` reached `SUCCEEDED`
- Replay returned 201 and `Idempotent-Replay: true`
- client-b GET returned 403
- `SHELL` job type returned 400
- Second worker job `a0842a5a-9d5a-40fe-951b-12673eded793` reached `SUCCEEDED`
- Pause drill: readiness and create timed out; after unpause job `9201decb-aade-4300-a2f6-baa7f8786ff2` reached `SUCCEEDED`
- Final backlog: `COMPLETED` 3, `SUCCEEDED` 3

## Status

- Overall: PASS for local unit, integration, and smoke
- Blockers: none for those commands
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL and two local processes were used. No p95/p99 was measured.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
- Relative Markdown links after the index updates: 92 files, 407 links, 0 missing
