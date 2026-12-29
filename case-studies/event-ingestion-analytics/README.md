# Event ingestion and analytics

Canonical case study for a fictional event ingestion API and Kafka-to-PostgreSQL aggregation worker. Chapters: 51 primary, then 21, 22, 27, and 35. Labs L10 and L12 are educational models. They do not prove this service's durable accept, inbox constraint, partition watermark, or PostgreSQL aggregates.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a local study module. Events, tenants, and users are synthetic. There is no arbitrary payload, PII, or production telemetry.

## What it does

- `POST /api/v1/events` accepts one event or a batch of at most 20. Status `202` is returned only after the accepted row and outbox row commit in PostgreSQL.
- `GET /api/v1/metrics?from=&to=&bucket=&type=` returns tenant-scoped tumbling-window counts. The query window is at most 24 hours. Only bucket `1m` is supported.
- Operator routes: `POST /api/v1/ops/retention`, `POST /api/v1/ops/recompute`, `GET /api/v1/ops/diagnostics`.

Event fields: `eventId`, `eventType`, `occurredAt`, and optional `tenant`. Allowed types are `PAGE_VIEW`, `CLICK`, and `PURCHASE`. Fields such as `payload`, `email`, `userId`, and `ip` are rejected.

Users: `producer-north`, `reader-north`, `producer-south`, `reader-south`, `operator`. Tenant comes from the authenticated client. A mismatched body tenant returns `403`. A client `X-Tenant-Id` header is ignored.

## Durable accept and Kafka contract

Accept is durable when PostgreSQL commits `accepted_events` and `outbox`. Kafka publish is asynchronous and at-least-once. Topic `analytics.events` uses schema version `1` and key = tenant id. The payload carries `eventId`, `eventVersion`, `tenantId`, `eventType`, `occurredAt`, and `acceptedAt`.

The unpublished outbox is capped at 1,000 rows. A full queue returns `503`. Request bodies are capped at 8 KB. `occurredAt` more than 5 minutes in the future, or older than 7 days, is rejected.

The consumer uses manual acknowledgement and `enable-auto-commit=false`. It inserts the inbox row and updates the aggregate or late quarantine in one SQL transaction, then acknowledges. It never commits the offset first. A duplicate event id is a no-op. A poison payload is written to `dead_letters` and then acknowledged so the partition can move.

This module does not claim exactly-once delivery across HTTP, Kafka, and PostgreSQL.

## Event-time windows

Windows are one-minute tumbling windows in UTC, half-open `[start, end)`. Allowed lateness is 2 minutes. An event is late when `watermark >= windowEnd + allowedLateness`. Late events are quarantined in `late_events` and counted. They do not update aggregates.

Watermarks are partition-local and persisted in `partition_watermarks`. The tenant key keeps one tenant on one partition. A global watermark would be the minimum watermark across partitions; this study does not compute that minimum. After restart, the stored partition watermark is reused. See [docs/adr-0001-sql-inbox-event-time-windows.md](docs/adr-0001-sql-inbox-event-time-windows.md) and [docs/backfill-recompute.md](docs/backfill-recompute.md).

Metrics cover unpublished lag, invalid events, duplicates, late events, and processing time. Labels stay coarse. Tenant id and event id are not metric tags.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/event-ingestion-analytics
export POSTGRES_HOST_PORT=5445
export KAFKA_HOST_PORT=9096
docker compose up -d
export POSTGRES_PORT=5445
export POSTGRES_PASSWORD=analytics-local-only
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9096
export ANALYTICS_PRODUCER_NORTH_PASSWORD=replace-local-producer-north
export ANALYTICS_READER_NORTH_PASSWORD=replace-local-reader-north
export ANALYTICS_PRODUCER_SOUTH_PASSWORD=replace-local-producer-south
export ANALYTICS_READER_SOUTH_PASSWORD=replace-local-reader-south
export ANALYTICS_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8095`. It refuses to start if a synthetic password is blank. Host port 5432 was already in use on the verification machine, so the smoke uses 5445. Kafka smoke uses 9096.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u producer-north:replace-local-producer-north \
  -H 'Content-Type: application/json' \
  -d '{"eventId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa","eventType":"CLICK","occurredAt":"2026-12-29T18:00:00Z"}' \
  http://127.0.0.1:8095/api/v1/events

curl -sS -u reader-north:replace-local-reader-north \
  'http://127.0.0.1:8095/api/v1/metrics?from=2026-12-29T17:00:00Z&to=2026-12-29T19:00:00Z&bucket=1m&type=CLICK'
```

Use a current UTC `occurredAt` inside the retention window. A south reader must not see north counts:

```bash
curl -sS -u reader-south:replace-local-reader-south \
  'http://127.0.0.1:8095/api/v1/metrics?from=2026-12-29T17:00:00Z&to=2026-12-29T19:00:00Z&bucket=1m'
```

## Failure drill

Stop Kafka after Compose is healthy. Accept still returns `202`. Diagnostics show unpublished lag. After Kafka returns, the relay publishes and metrics catch up. See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B verify
./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B verify -Pintegration
```

Integration tests start real PostgreSQL 18.7 and Kafka 4.4.0 containers. They do not mock the database or the broker.

Load script: `scripts/load-events.sh`. It reports local elapsed time and a lag snapshot. Those figures are not a throughput claim.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 50 accepted events per second at peak
- accept p99 under 200 ms on one local process
- aggregation lag under 5 seconds while Kafka and PostgreSQL are healthy
- one PostgreSQL, one Kafka broker, one application process

Limits:

- Synthetic events only. No PII and no free-form payload.
- Partition-local watermarks. No global watermark.
- Late events are quarantined, not applied.
- Recompute is bounded to 24 hours and 1,000 accepted events.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Producer -->|HTTP basic| API[Ingest API]
  Reader -->|HTTP basic| API
  API --> PG[(PostgreSQL accept, inbox, aggregates)]
  API --> Outbox[Outbox relay]
  Outbox --> Kafka[Kafka analytics.events]
  Kafka --> Worker[Aggregation worker]
  Worker --> PG
```

```mermaid
sequenceDiagram
  participant Producer
  participant API
  participant PG as PostgreSQL
  participant Relay
  participant Kafka
  participant Worker
  Producer->>API: POST /api/v1/events
  API->>PG: commit accepted event and outbox
  API-->>Producer: 202
  Relay->>PG: claim unpublished
  Relay->>Kafka: publish key=tenant
  Kafka->>Worker: deliver at least once
  Worker->>PG: inbox plus aggregate or late quarantine
  Worker->>Kafka: ack after commit
```
