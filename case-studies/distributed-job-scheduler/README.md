# Distributed job scheduler

Canonical case study for a persistent scheduler. Chapters: 40 primary, then 11, 12, and 27. Labs L05 and L08 are educational models. They do not prove this service's PostgreSQL claims, leases, or sink fencing.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This module runs allowlisted demo jobs only. It does not execute shell commands, arbitrary code, or outbound network calls. Cron expressions are documented as a later extension and are not implemented.

## What it does

- `POST /api/v1/jobs` creates a one-time job or a bounded fixed-interval job. `Idempotency-Key` is required. The response is `201` and `ACTIVE`.
- `GET /api/v1/jobs/{id}` returns a job owned by the caller.
- `POST /api/v1/jobs/{id}/pause` and `/resume` change schedule state.
- `GET /api/v1/jobs/{id}/runs` lists occurrence runs.
- Operator `GET /api/v1/ops/backlog` shows job and run counts.

Job states are `ACTIVE`, `PAUSED`, and `COMPLETED`. Run states are `PENDING`, `RUNNING`, `SUCCEEDED`, `FAILED`, and `RETRY_SCHEDULED`.

Workers claim rows with `FOR UPDATE SKIP LOCKED`, take a lease, and increment a fencing generation. The effect sink checks that generation, worker ID, and lease expiry in the same transaction as the effect write. A stale worker is rejected. Handlers are idempotent: the sink stores one effect per run ID. The module does not claim exactly-once side effects.

Misfire policy is `COALESCE` by default: only the latest missed occurrence is created. `CATCH_UP` creates up to `catchUpLimit` missed occurrences per poll, then continues on later polls. Recurrence is bounded to 1–24 occurrences and an interval of 60–86400 seconds.

Times are UTC `Instant` values. The injected `Clock` is the authority for due checks and lease expiry. Clock skew between workers can steal a lease early; fencing still protects the sink. If PostgreSQL is down, claims stop. The process does not fall back to in-process exclusivity.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/distributed-job-scheduler
export POSTGRES_HOST_PORT=5435
docker compose up -d
export POSTGRES_PORT=5435
export POSTGRES_USER=scheduler
export POSTGRES_DB=job_scheduler
export POSTGRES_PASSWORD=scheduler-local-only
export SCHEDULER_CLIENT_A_PASSWORD=replace-local-client-a
export SCHEDULER_CLIENT_B_PASSWORD=replace-local-client-b
export SCHEDULER_OPERATOR_PASSWORD=replace-local-operator
export WORKER_ID=worker-1
export APP_PORT=8084
../../mvnw -f pom.xml -B spring-boot:run
```

A second local worker shares the same database:

```bash
export WORKER_ID=worker-2
export APP_PORT=8085
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to loopback. It refuses to start if a synthetic password is blank. Compose publishes PostgreSQL on loopback only.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

Backlog CLI:

```bash
SCHEDULER_OPERATOR_PASSWORD=replace-local-operator APP_PORT=8084 bash scripts/backlog.sh
```

## Synthetic examples

```bash
curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-job-a1' \
  -d '{"jobType":"SYNTHETIC_REPORT","scheduleKind":"ONE_TIME","runAt":"2026-12-28T12:00:00Z","payload":{"reportName":"daily"}}' \
  http://127.0.0.1:8084/api/v1/jobs
```

Use a `runAt` that is already due, then poll `GET /api/v1/jobs/{id}/runs` until the run is `SUCCEEDED`.

## Context

```mermaid
flowchart LR
  Client --> API[Scheduler API on loopback]
  API --> PG[(PostgreSQL)]
  Worker1[Worker 1] --> PG
  Worker2[Worker 2] --> PG
  Worker1 --> Sink[Effect sink]
  Worker2 --> Sink
  Sink --> PG
```

## Claim, fence, and write

```mermaid
sequenceDiagram
  participant W as Worker
  participant P as PostgreSQL
  participant S as Effect sink
  W->>P: SKIP LOCKED claim and increment fencing generation
  W->>S: Write effect with generation and lease
  S->>P: Reject if generation, owner, or lease is stale
  S->>P: Insert one effect per run ID
  W->>P: Mark SUCCEEDED only with the same generation
```

## Events

Events are stored in `job_events`. There is no Kafka topic in this module.

| Field | Meaning |
| --- | --- |
| `eventId` | Unique event ID |
| `eventType` | `job.created`, `job.paused`, `job.resumed`, `run.claimed`, `run.succeeded`, `run.failed`, `run.retry_scheduled`, `effect.stale_rejected` |
| `eventVersion` | `1` |
| `occurredAt` | UTC instant |
| `correlationId` | Request or job correlation |
| `jobId` / `runId` | Aggregate identity |
| `status` | State after the event |

Ordering is per job as rows are inserted. Delivery to an external broker is out of scope.

## Assumptions, SLO, and cost

These figures are hypothetical study assumptions, not measurements.

- Capacity: 20 creates/s and 50 claims/s on one local PostgreSQL.
- SLO: 99% of due synthetic reports reach `SUCCEEDED` within 15 seconds while the database is healthy.
- Cost: one local process pair and one PostgreSQL container. No paid API.

## Trade-offs

See [docs/adr-0001-claim-lease-fencing.md](docs/adr-0001-claim-lease-fencing.md).

## Failure drill

See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f case-studies/distributed-job-scheduler/pom.xml -B verify
./mvnw -f case-studies/distributed-job-scheduler/pom.xml -B verify -Pintegration
```

Unit tests cover allowlisting, due scheduling, misfire, pause/resume, retries, and old leases with an injected clock. Integration tests use PostgreSQL Testcontainers for competing claims, lease recovery, stale sink rejection, occurrence dedup, restart, interruption between effect and completion, and cross-owner reads.

## Limits

- One allowlisted job type: `SYNTHETIC_REPORT`.
- No cron parser.
- No multi-region clock sync.
- Local unit and integration evidence is not a production guarantee.
