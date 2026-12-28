# Notification platform

Canonical case study for asynchronous notification orchestration. Chapters: 39 primary, then 21, 22, and 23. Labs L08, L09, and L10 are educational models. They do not prove this service's PostgreSQL constraints, Kafka relay, consumer inbox, or fake providers.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This module does not send real email, SMS, or push. Channel adapters are local fakes.

## What it does

- `POST /api/v1/notifications` accepts a template, channel, synthetic recipient, and payload. `Idempotency-Key` is required. The response is `202` and `PENDING`.
- `GET /api/v1/notifications/{id}` returns a notification owned by the caller.
- `POST /api/v1/notifications/{id}/retry` is operator-only. It reopens a `FAILED` notification and writes an audit row.
- Operator routes under `/api/v1/ops` show backlog counts, list dead letters, and replay one recorded event.

Statuses are `PENDING`, `PROCESSING`, `SENT`, `RETRY_SCHEDULED`, `FAILED`, and `UNKNOWN`. `202` means accepted. `SENT` means the fake provider accepted the delivery.

Consent is checked before accept and again before send. Invalid templates and recipients are rejected. Payload keys and values are bounded. Logs record notification ID and channel, not payload text.

EMAIL and PUSH fakes honor an idempotency token. SMS does not. A timeout after accept on SMS becomes `UNKNOWN` and is not resent.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/notification-platform
export POSTGRES_HOST_PORT=5434
docker compose up -d
export POSTGRES_PORT=5434
export POSTGRES_PASSWORD=notifications-local-only
export NOTIFICATION_CLIENT_A_PASSWORD=replace-local-client-a
export NOTIFICATION_CLIENT_B_PASSWORD=replace-local-client-b
export NOTIFICATION_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8083`. It refuses to start if a synthetic password is blank. Compose publishes PostgreSQL and Kafka on loopback only. Host port 5432 was already in use on the verification machine, so the smoke used 5434.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

Backlog CLI:

```bash
NOTIFICATION_OPERATOR_PASSWORD=replace-local-operator bash scripts/backlog.sh
```

## Synthetic examples

```bash
curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-notify-a1' \
  -d '{"templateId":"welcome","channel":"EMAIL","recipient":"user-a@example.test","payload":{"name":"Ada"}}' \
  http://127.0.0.1:8083/api/v1/notifications
```

## Context

```mermaid
flowchart LR
  Client --> API[Notifications on loopback]
  API --> PG[(PostgreSQL)]
  API --> Relay[Outbox relay]
  Relay --> Kafka[(Kafka)]
  Kafka --> Worker[Delivery worker]
  Worker --> Fake[Fake email SMS push]
  Worker --> PG
```

## Accept then deliver

```mermaid
sequenceDiagram
  participant C as Client
  participant A as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  participant W as Worker
  participant F as Fake provider
  C->>A: POST /api/v1/notifications
  A->>P: insert PENDING and outbox
  A-->>C: 202 PENDING
  R->>K: publish notification.accepted
  K->>W: consume with inbox dedup
  W->>F: send with delivery token
  W->>P: SENT or RETRY_SCHEDULED or FAILED or UNKNOWN
```

## Event contract

Topic `notification.events`. Partition key is the recipient. Schema version 1. Ordering is per recipient, not across the topic.

| Field | Meaning |
| --- | --- |
| `eventId` | Stable UUID generated with the outbox row |
| `eventType` | `notification.accepted`, `notification.retry_due`, `notification.retry_scheduled`, `notification.sent`, `notification.failed`, `notification.unknown` |
| `eventVersion` | `1` |
| `occurredAt` | UTC instant |
| `correlationId` | Request correlation ID |
| `notificationId` | Notification UUID |
| `recipient` | Synthetic recipient |
| `status` | Resulting status |

## Assumptions

These figures are hypothetical study assumptions. They are not measurements.

| Item | Assumption |
| --- | --- |
| Retry budget | 3 attempts, 2 second base delay, up to 1000 ms deterministic jitter |
| Provider timeout | 2 seconds |
| Local SLO | A loopback accept completes against one local PostgreSQL. Delivery is asynchronous |
| Kafka | One local broker. Publish timeout 5 seconds |
| Cost | One local PostgreSQL and one local Kafka. No cloud bill is estimated |

## Trade-offs

See [docs/adr-0001-accepted-versus-delivered.md](docs/adr-0001-accepted-versus-delivered.md).

## Limits

- One process, one PostgreSQL, one Kafka broker, in-process fakes.
- No real SMTP, SMS, or push provider.
- `UNKNOWN` requires manual reconciliation.
- No production guarantee.

## Failure drill

[docs/failure-drill.md](docs/failure-drill.md)

## Recovery runbook

1. If Kafka is down, accepts still commit with unpublished outbox rows.
2. Restore Kafka.
3. The relay republishes unpublished rows. The inbox ignores a repeated `eventId`.
4. Inspect dead letters as `operator`, authorize the replay, and replay one recorded event.

## Tests

```bash
./mvnw -f case-studies/notification-platform/pom.xml -B verify
./mvnw -f case-studies/notification-platform/pom.xml -B verify -Pintegration
```

Integration tests start PostgreSQL 18.7 and Kafka 4.4.0 with Testcontainers.
