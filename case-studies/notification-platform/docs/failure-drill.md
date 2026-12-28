# Failure drill — Kafka unavailable after accept

- Date: 2026-12-28
- Module: `case-studies/notification-platform`
- Status: PASS. The local Compose drill paused Kafka, accept still returned 202, unpublished outbox rows remained, and after unpause the outbox drained and the notification reached SENT.

## Hypothesis

Accept still returns 202 while Kafka is paused. The outbox keeps unpublished rows. After Kafka returns, the relay publishes and the fake provider records one delivery.

## Setup

Local Compose PostgreSQL and Kafka on loopback. Synthetic clients only.

## Injection

Pause the Kafka container after the service is healthy.

## Observation

The Compose smoke paused `notification-platform-kafka-1` and observed:

- accept of `user-a@example.test` returned 202 and `PENDING`, id `ec785d80-57fe-467b-85aa-ada1d7f62b76`
- unpublished outbox count was 1
- after unpause, unpublished count became 0
- the notification reached `SENT`

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Accept succeeds without Kafka | Local Compose drill returned 202 |
| Outbox remains unpublished during the pause | Unpublished count was 1 |
| Relay recovers after Kafka returns | Unpublished count became 0 and the notification reached SENT |

## Rollback

Unpause Kafka. The scheduled relay publishes remaining rows.

## DLQ replay runbook

1. Authenticate as `operator`.
2. `GET /api/v1/ops/dead-letters` and inspect `eventId`, `notificationId`, and `reason`.
3. Confirm the notification is `FAILED` or `UNKNOWN`. Do not replay `UNKNOWN` without a manual provider check.
4. `POST /api/v1/ops/dead-letters/{eventId}/replay` with a new `Idempotency-Key`.
5. The audit row records the operator. The relay publishes `notification.retry_due`.

## Evidence

[docs/evidence/2026-12-28-notification-platform.md](../../../docs/evidence/2026-12-28-notification-platform.md)
