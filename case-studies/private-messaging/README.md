# Private messaging

Canonical case study for authenticated two-person conversations. Chapters: 41 primary, then 5, 21, 22, and 33. Labs L10 and L11 are educational models. They do not prove this service's PostgreSQL constraints, keyset history, Kafka relay, or consumer inbox.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This module does not provide end-to-end encryption. Message bodies are stored in PostgreSQL as plaintext. A real deployment would terminate TLS at the edge. Privacy-by-design notes are in [docs/privacy-threat-model.md](docs/privacy-threat-model.md).

## What it does

- `POST /api/v1/conversations` creates or returns the conversation for the caller and `peerId`. The same pair is idempotent. The response is `201`.
- `POST /api/v1/conversations/{id}/messages` persists a message with `clientMessageId` and `text`. The response is `201` and `PERSISTED`.
- `GET /api/v1/conversations/{id}/messages?before=&limit=` returns newest-first history. `before` is a sequence cursor, never an offset. `nextBefore` is the last sequence on the page when more rows exist.
- `POST /api/v1/conversations/{id}/read-receipt` advances the caller's read high-watermark. A lower sequence does not regress the watermark.

HTTP Basic uses synthetic clients `client-a`, `client-b`, and `client-c`. Every conversation call checks membership. A non-member, or an unknown id, receives `404` and `Conversation not found`.

Message text is 1–2000 characters. `clientMessageId` is 8–64 characters from `[A-Za-z0-9._-]`. The unique key is `(conversation, sender, clientMessageId)`. A retry with the same text returns the original message. A retry with different text returns `409`.

Sequence numbers increase per conversation. Allocation takes `SELECT ... FOR UPDATE` on the conversation row, then writes the message and outbox row in the same transaction. Sends on one hot conversation serialize on that row.

History uses keyset pagination: `sequence < before`, ordered by `sequence DESC`. Already allocated sequences do not move. A newer insert can appear on a fresh first page. Walking older pages with the returned cursor does not skip or duplicate the sequences that were already allocated.

Delivery states:

| State | Meaning |
| --- | --- |
| `PERSISTED` | The message and outbox row committed. The peer has not been marked delivered |
| `DELIVERED` | The Kafka projection applied `message.persisted` |
| `READ` | The peer read high-watermark is at least this sequence |

`201` means accepted and persisted. It does not mean delivered or read.

Logs record conversation id, message id, and sequence. They do not record message text. Metrics use `messaging_operations` with `action` and `outcome` only.

Retention is documented as 30 days in `app.retention-days`. This module does not run an automatic purge.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/private-messaging
export POSTGRES_HOST_PORT=5436
export KAFKA_HOST_PORT=9093
docker compose up -d
export POSTGRES_PORT=5436
export POSTGRES_PASSWORD=messaging-local-only
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9093
export MESSAGING_CLIENT_A_PASSWORD=replace-local-client-a
export MESSAGING_CLIENT_B_PASSWORD=replace-local-client-b
export MESSAGING_CLIENT_C_PASSWORD=replace-local-client-c
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8086`. It refuses to start if a synthetic password is blank. Compose publishes PostgreSQL and Kafka on loopback only. Host port 5432 was already in use on the verification machine, so the smoke used 5436. Kafka host port 9093 avoided a clash with other local brokers.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -d '{"peerId":"client-b"}' \
  http://127.0.0.1:8086/api/v1/conversations

curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -d '{"clientMessageId":"client-msg-1","text":"hello from a"}' \
  http://127.0.0.1:8086/api/v1/conversations/$CONVERSATION_ID/messages

curl -sS -u client-b:replace-local-client-b \
  "http://127.0.0.1:8086/api/v1/conversations/$CONVERSATION_ID/messages?limit=20"

curl -sS -u client-b:replace-local-client-b \
  -H 'Content-Type: application/json' \
  -d '{"sequence":1}' \
  http://127.0.0.1:8086/api/v1/conversations/$CONVERSATION_ID/read-receipt
```

A `client-c` history or send on that conversation returns `404`.

## Context

```mermaid
flowchart LR
  Client --> API[Messaging on loopback]
  API --> PG[(PostgreSQL)]
  API --> Relay[Outbox relay]
  Relay --> Kafka[(Kafka)]
  Kafka --> Projection[Delivery projection]
  Projection --> PG
```

## Persist then project

```mermaid
sequenceDiagram
  participant A as Client A
  participant API as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  participant C as Projection
  participant B as Client B
  A->>API: POST /conversations/{id}/messages
  API->>P: lock conversation, insert message and outbox
  API-->>A: 201 PERSISTED
  R->>K: publish message.persisted key=conversationId
  K->>C: consume with inbox dedup
  C->>P: delivery_projection
  B->>API: GET history
  API-->>B: DELIVERED
  B->>API: POST read-receipt
  API->>P: monotonic watermark
```

## Event contract

Topic `messaging.events`. Partition key is the conversation id. Schema version 1. Ordering is per conversation, not across the topic. The payload omits message text.

| Field | Meaning |
| --- | --- |
| `eventId` | Stable UUID generated with the outbox row |
| `eventType` | `message.persisted` |
| `eventVersion` | `1` |
| `occurredAt` | UTC instant |
| `correlationId` | Request correlation ID |
| `conversationId` | Conversation UUID |
| `messageId` | Message UUID |
| `sequence` | Per-conversation sequence |
| `senderId` | Synthetic sender |

The relay publishes at-least-once. The consumer inbox unique `event_id` and `ON CONFLICT DO NOTHING` on the projection make a replay a no-op. Kafka acknowledgement is not a cross-system commit with PostgreSQL.

## Assumptions

These figures are hypothetical study assumptions. They are not measurements.

| Item | Assumption |
| --- | --- |
| Conversation size | Two members only |
| Text | At most 2000 characters |
| History page | Default 20, maximum 50 |
| Retention | 30 days documented; purge not implemented |
| Local SLO | A loopback persist completes against one local PostgreSQL. Delivery projection is asynchronous |
| Kafka | One local broker. Publish timeout 5 seconds |
| Cost | One local PostgreSQL and one local Kafka. No cloud bill is estimated |

## Trade-offs

See [docs/adr-0001-sequence-and-delivery.md](docs/adr-0001-sequence-and-delivery.md).

## Limits

- One process, one PostgreSQL, one Kafka broker.
- REST only. WebSocket and SSE are not implemented.
- No end-to-end encryption. Bodies are stored in plaintext.
- No automatic retention purge.
- Hot conversation sends serialize on one row lock.
- No production guarantee.

## Failure drill

[docs/failure-drill.md](docs/failure-drill.md)

## Recovery runbook

1. If Kafka is down, sends still commit with unpublished outbox rows and stay `PERSISTED`.
2. Restore Kafka.
3. The relay republishes unpublished rows. The inbox ignores a repeated `eventId`.
4. History then shows `DELIVERED` after the projection applies.

## Tests

```bash
./mvnw -f case-studies/private-messaging/pom.xml -B verify
./mvnw -f case-studies/private-messaging/pom.xml -B verify -Pintegration
```

Integration tests start PostgreSQL 18.7 and Kafka 4.4.0 with Testcontainers.
