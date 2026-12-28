# ADR 0001 — Accepted versus delivered, fake providers, and ambiguous timeouts

- Status: accepted for the local study module
- Date: 2026-12-28

## Context

A client wants a notification accepted quickly. Delivery can fail, time out, or be retried. A fake provider may accept a message and then lose the acknowledgement. Blind resend can duplicate SMS when the provider has no idempotency token.

## Decision

- `POST /api/v1/notifications` returns `202` and `PENDING`. That means the command was stored with an outbox row. It does not mean the recipient received anything.
- The relay publishes Kafka events keyed by recipient. Order is per recipient partition key, not global.
- EMAIL and PUSH fakes honor an idempotency token equal to the notification ID. A timeout after accept is retried with the same token.
- The SMS fake has no idempotency token. A timeout after accept becomes `UNKNOWN` and is not resent.
- Transient failures use bounded retries with deterministic jitter from the notification ID. Permanent failure and exhausted retries go to `FAILED` and `dead_letters`.
- Operator retry and dead-letter replay are authorized, audited, and idempotent.

## Consequences

- Clients must poll `GET /api/v1/notifications/{id}` for `SENT`.
- `UNKNOWN` needs manual reconciliation. The module does not guess.
- Kafka acknowledgement is not a cross-system commit with PostgreSQL.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| Send inside the request thread | A slow fake provider would hold the HTTP request |
| Always retry timeouts | SMS without a provider token can duplicate |
| Exactly-once from Kafka | The broker does not commit the provider side effect |

## Evidence

See [docs/evidence/2026-12-28-notification-platform.md](../../../docs/evidence/2026-12-28-notification-platform.md).
