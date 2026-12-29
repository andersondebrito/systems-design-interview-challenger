# Evidence — Multi-tenant recruitment

- Date: 2026-12-29
- Operator: local agent run
- Git revision: working tree on `7f1f6eb`, not committed
- Scope: `case-studies/multi-tenant-recruitment`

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
| `./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B verify` | 0 | PASS, 6 tests. Finished 2026-12-29T16:25:26Z |
| `./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B verify -Pintegration` first run | 1 | FAIL, Failsafe 9 tests, 1 failure. Finished 2026-12-29T16:25:58Z |
| `./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B verify -Pintegration` after version-check order fix | 0 | PASS, Surefire 6, Failsafe 9. Finished 2026-12-29T16:26:35Z |
| Local Compose smoke on `127.0.0.1:8093` | 0 | PASS |
| Kafka pause drill | 0 | PASS |
| `scripts/load-applications.sh` | 0 | `measured_local_elapsed_seconds=0.282` |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite including multi-tenant recruitment 6. Finished 2026-12-29T16:29:50Z |
| `./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B clean verify` | 0 | PASS, 6 tests. Finished 2026-12-29T16:30:06Z |
| Relative Markdown link check | 0 | 141 files, 680 links, 0 missing |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5443`.

The first integration run failed `concurrentStatusUpdatesDoNotLoseHistory`: losers returned `409` because the pipeline check ran before the version check. The service now rejects a stale `If-Match` first. That first run is not a passed test.

## Test summary

Unit and slice, Surefire:

- `RecruitmentApiWebTest`: 3
- `DomainRulesTest`: 3
- Total: 6, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `MultiTenantRecruitmentIT`: 9
- Total: 9, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 9

Categories:

- Negative: missing idempotency key, unauthenticated create, illegal transition, hiring-manager early pipeline, stale `If-Match`
- Concurrent: six status patches with the same version; one succeeds, five return 412, history length stays 2
- Retry: repeated idempotency key replays the stored body
- Isolation: south recruiter cannot list, patch, or read north history; forged `X-Tenant-Id` is ignored
- Idempotency: reused key with a different payload and duplicate candidate+job application return conflict
- Database invariant: composite foreign key rejects a south application that points at a north job
- Pagination: north pages stay tenant-scoped; south count stays 1
- Outbox: crash after publish leaves an unpublished row; inbox dedup ignores a second apply
- Retention: admin deletes an old rejected application; recruiter retention is forbidden

## Coverage

Unit-only after the first `verify` at 2026-12-29T16:25:26Z:

- Domain lines 120/134 = 89.6%
- Domain branches 81/119 = 68.1%
- Module lines 205/766 = 26.8%
- Module branches 109/250 = 43.6%

After the passing integration run at 2026-12-29T16:26:35Z:

- Domain lines 122/134 = 91.0%
- Domain branches 84/119 = 70.6%
- Module lines 703/766 = 91.8%
- Module branches 172/250 = 68.8%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health and readiness `UP` on 8093
- Unauthenticated GET returned 401
- Job create `smoke-job-1` returned id `096ae271-9e1d-4964-a75f-e82fbf5511dd`
- Replay returned the same body
- Apply returned id `b740bcbc-2028-43b4-b85a-eba7ac9e473c`, status `APPLIED`, version 1
- Patch to `REVIEW` returned version 2
- Stale `If-Match: 1` returned 412
- History listed `APPLIED` then `REVIEW`
- South list with `X-Tenant-Id: tenant-north` returned `tenantCount` 0
- South history of the north application returned 404
- Recruiter audit returned 403
- Admin audit listed 3 entries
- OpenAPI listed jobs, applications, status, and history routes

Kafka pause drill:

- During pause, job create returned 201
- Unpublished outbox count was 1
- After unpause, unpublished outbox count was 0

Load script:

- `measured_local_elapsed_seconds=0.282`
- One job create and one application write were issued
- These figures are local elapsed times only. They are not a capacity claim

## Status

- Overall: PASS for local unit, integration, smoke, and Kafka pause drill
- Blockers: none after the version-check order fix
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL, one Kafka broker, and one local process were used. Tenants and candidates are synthetic. RLS is documented and not enabled. This is not a hiring product and does not rank candidates.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
