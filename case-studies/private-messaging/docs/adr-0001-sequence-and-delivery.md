# ADR 0001 — Per-conversation sequence, keyset history, and persisted versus delivered

- Status: accepted for the local study module
- Date: 2026-12-28

## Context

Two members need a stable history, retry-safe sends, and a read watermark that does not move backward. A client `201` must not be confused with delivery. Kafka can redeliver. A hot conversation can serialize writes.

## Decision

- Allocate `sequence` under `SELECT ... FOR UPDATE` on the conversation row. Unique `(conversation_id, sequence)` is the tie-breaker if two writers ever raced without the lock.
- History is keyset on `sequence DESC`. `before` means `sequence < before`. The API returns `nextBefore`, never an offset.
- Unique `(conversation_id, sender_id, client_message_id)` makes a retry idempotent. Different text with the same client id is `409`.
- Read high-watermark is monotonic. A lower receipt leaves the stored value unchanged.
- Persist the message and outbox row in one transaction. `201` and `PERSISTED` mean stored. `DELIVERED` means the projection applied. `READ` means the peer watermark covers the sequence.
- Kafka partition key is the conversation id. The consumer inbox unique `event_id` makes replay a no-op. Global topic order is not promised.
- Non-members receive `404` so conversation existence is not leaked.
- This module stores plaintext bodies. It does not claim end-to-end encryption.

## Consequences

- Sends on one conversation serialize on the row lock. That is the documented hot-conversation contention.
- Clients poll history for `DELIVERED` and `READ`.
- A crash after Kafka publish and before `published_at` can republish. The inbox absorbs the duplicate.
- Retention of 30 days is a documented policy. Automatic deletion is not implemented.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| Offset pagination | Concurrent inserts shift offsets and create gaps or duplicates |
| Timestamp-only order | Clock ties need a documented secondary key; sequence is the access path |
| Mark delivered in the send transaction | Delivery would wait on Kafka inside the HTTP request |
| Exactly-once from Kafka | The broker does not commit the PostgreSQL projection |

## Evidence

See [docs/evidence/2026-12-28-private-messaging.md](../../../docs/evidence/2026-12-28-private-messaging.md).
