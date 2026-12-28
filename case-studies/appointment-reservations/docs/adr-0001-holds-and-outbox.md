# ADR 0001 — Slot locks, hold expiry, and transactional outbox

- Status: accepted for the local study module
- Date: 2026-12-28

## Context

Two clients may try to hold the same appointment slot. A hold must expire without cancelling a confirmation. Reservation state and the outbound event must survive a crash between the database commit and Kafka.

## Decision

- Create locks the slot row with `SELECT ... FOR UPDATE` and inserts a `HELD` reservation.
- A partial unique index allows one `HELD` or `CONFIRMED` row per slot. Insert uses `ON CONFLICT DO NOTHING` so a unique conflict does not abort the PostgreSQL transaction.
- Confirm, cancel, and expire update by reservation version. Expire also requires `status = 'HELD'` through the domain transition after a locked claim of due holds.
- Idempotency stores the principal, action, key, payload hash, and response in the same transaction as the reservation change.
- The outbox row is written in that same transaction. The relay publishes at-least-once and marks the row after the Kafka acknowledgement. The consumer inserts `eventId` into `consumer_inbox` and updates the projection in one transaction.

## Consequences

- Bookers of one slot serialize on the slot row. Other slots proceed independently.
- A confirmed reservation is not expired by the worker, even if `expires_at` is in the past.
- A crash after publish and before mark republishes the same event ID. The inbox makes the second delivery a no-op.
- Kafka acknowledgement does not commit PostgreSQL, and a PostgreSQL commit does not publish Kafka.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| Optimistic version only | Two inserts can still succeed without a unique active-slot constraint |
| Process-local lock | A second instance would not share the lock |
| Publish inside the request thread | A Kafka outage would fail the hold even though the slot was free |
| Broker exactly-once claim | The consumer still needs a durable inbox across process restarts |

## Evidence

See [docs/evidence/2026-12-28-appointment-reservations.md](../../../docs/evidence/2026-12-28-appointment-reservations.md).
