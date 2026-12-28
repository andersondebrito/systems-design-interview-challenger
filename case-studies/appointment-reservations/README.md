# Appointment reservations

Canonical case study for holding, confirming, and cancelling appointment slots. Chapters: 46 primary, then 7, 14, 23, and 28. Labs L01, L05, L09, and L10 are educational models. They do not prove this service's PostgreSQL constraints, Kafka relay, or consumer inbox.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

The quarantined Spring recipe under `labs/legacy/examples/spring-recipe/` was reviewed as a sketch only. It is not certified code and is not this module.

## What it does

- `GET /api/v1/slots` lists the synthetic catalogue and whether each slot is free.
- `POST /api/v1/reservations` holds a slot. `Idempotency-Key` is required.
- `GET /api/v1/reservations/{id}` returns a reservation owned by the caller.
- `POST /api/v1/reservations/{id}/confirm` confirms a live hold.
- `POST /api/v1/reservations/{id}/cancel` cancels a hold or a confirmation.

States are `HELD`, `CONFIRMED`, `CANCELLED`, and `EXPIRED`. A hold expires after 120 seconds. The expiry worker uses compare-and-set on `HELD`, so a confirmed reservation stays confirmed.

One active hold or confirmation exists per slot. The create path locks the slot row and the partial unique index `reservations_one_active_slot_uidx` rejects a second active row.

Idempotency is keyed by authenticated principal, action, and key, plus a payload hash. The same key and payload replay the stored outcome. The same key with a different payload returns `409`.

Reservation writes and outbox rows commit together. The relay publishes Kafka events with stable event IDs. Delivery is at-least-once. The consumer inbox deduplicates in the same transaction as the projection. A Kafka acknowledgement is not an atomic commit across PostgreSQL and Kafka.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/appointment-reservations
export POSTGRES_HOST_PORT=5433
docker compose up -d
export POSTGRES_PORT=5433
export POSTGRES_PASSWORD=reservations-local-only
export RESERVATION_CLIENT_A_PASSWORD=replace-local-client-a
export RESERVATION_CLIENT_B_PASSWORD=replace-local-client-b
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8082`. It refuses to start if a synthetic client password is blank. Compose publishes PostgreSQL and Kafka on loopback only. Host port 5432 was already in use on the verification machine, so the smoke used 5433.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u client-a:replace-local-client-a \
  http://127.0.0.1:8082/api/v1/slots

curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-hold-a1' \
  -d '{"slotId":"11111111-1111-1111-1111-111111111111"}' \
  http://127.0.0.1:8082/api/v1/reservations

curl -sS -u client-b:replace-local-client-b \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-hold-b1' \
  -d '{"slotId":"11111111-1111-1111-1111-111111111111"}' \
  http://127.0.0.1:8082/api/v1/reservations
```

A local smoke on 2026-12-28 observed:

- `client-a` hold of slot `11111111-...` returned `201` and `HELD`
- replay of the same key returned `201` and `Idempotent-Replay: true`
- `client-b` hold of the same slot returned `409`
- `client-b` hold of slot `22222222-...` returned `201`
- confirm of the first reservation returned `CONFIRMED`

## Context

```mermaid
flowchart LR
  Client --> API[Reservations on loopback]
  API --> PG[(PostgreSQL)]
  API --> Relay[Outbox relay]
  Relay --> Kafka[(Kafka)]
  Kafka --> Consumer[Inbox and projection]
  Consumer --> PG
```

## Hold and confirm

```mermaid
sequenceDiagram
  participant C as Client
  participant A as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  C->>A: POST /api/v1/reservations
  A->>P: lock slot, insert HELD, insert outbox
  A-->>C: 201 HELD
  R->>P: read unpublished outbox
  R->>K: publish reservation.held
  R->>P: mark published
  C->>A: POST /confirm
  A->>P: CAS HELD to CONFIRMED and outbox
  A-->>C: 200 CONFIRMED
```

## Event contract

Topic `reservation.events`. Partition key is the slot ID. Schema version 1.

| Field | Meaning |
| --- | --- |
| `eventId` | Stable UUID generated with the outbox row |
| `eventType` | `reservation.held`, `reservation.confirmed`, `reservation.cancelled`, `reservation.expired` |
| `eventVersion` | `1` |
| `occurredAt` | UTC instant |
| `reservationId` | Reservation UUID |
| `slotId` | Slot UUID |
| `status` | Resulting reservation status |

## Assumptions

These figures are hypothetical study assumptions. They are not measurements.

| Item | Assumption |
| --- | --- |
| Hold TTL | 120 seconds |
| Catalogue | Four synthetic slots |
| Local SLO | A loopback hold completes against one local PostgreSQL. No public availability target |
| Kafka | One local broker. Publish timeout 5 seconds |
| Cost | One local PostgreSQL and one local Kafka. No cloud bill is estimated |

## Trade-offs

See [docs/adr-0001-holds-and-outbox.md](docs/adr-0001-holds-and-outbox.md). The slot row lock plus partial unique index serializes bookers of one slot. Optimistic versioning alone would still need that unique index.

## Limits

- One process, one PostgreSQL, one Kafka broker.
- No payment, waitlist, or calendar sync.
- Expiry is bounded batch work, not a per-row timer.
- No production guarantee.

## Failure drill

[docs/failure-drill.md](docs/failure-drill.md)

## Recovery runbook

1. If Kafka is down, holds still commit with unpublished outbox rows.
2. Restore Kafka.
3. The relay republishes unpublished rows. The inbox ignores a repeated `eventId`.
4. If a relay publishes and dies before marking the row, the next pass republishes the same event ID.

## Tests

```bash
./mvnw -f case-studies/appointment-reservations/pom.xml -B verify
./mvnw -f case-studies/appointment-reservations/pom.xml -B verify -Pintegration
```

Integration tests start PostgreSQL 18.7 and Kafka 4.4.0 with Testcontainers.
