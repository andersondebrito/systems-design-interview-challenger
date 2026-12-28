# Failure drill — Kafka unavailable after persist

- Date: 2026-12-28
- Module: `case-studies/private-messaging`
- Status: PASS. The local Compose drill paused Kafka, send still returned 201 and `PERSISTED`, one unpublished outbox row remained, and after unpause the unpublished count became 0 and history showed `DELIVERED`.

## Hypothesis

Send still returns `201` and `PERSISTED` while Kafka is paused. The outbox keeps unpublished rows. After Kafka returns, the relay publishes and history shows `DELIVERED`.

## Setup

Local Compose PostgreSQL on `127.0.0.1:5436` and Kafka on `127.0.0.1:9093`. Synthetic clients only. Conversation `693425c0-9540-42ba-8166-b04281e5eed5`.

## Injection

Pause `private-messaging-kafka-1` after the service was healthy.

## Observation

- send of `client-msg-2` returned 201 and `PERSISTED`, id `01be9d59-ed0e-4a45-b40b-3d70b4d726ed`, sequence 2
- unpublished outbox count was 1
- history during the pause showed sequence 2 as `PERSISTED`
- after unpause, unpublished count became 0
- history showed sequence 2 as `DELIVERED`

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Send succeeds without Kafka | Local Compose drill returned 201 and `PERSISTED` |
| Outbox remains unpublished during the pause | Unpublished count was 1 |
| Relay recovers after Kafka returns | Unpublished count became 0 |
| History becomes `DELIVERED` | Sequence 2 was `DELIVERED` after unpause |

## Rollback

Unpause Kafka. The scheduled relay publishes remaining rows.

## Evidence

[docs/evidence/2026-12-28-private-messaging.md](../../../docs/evidence/2026-12-28-private-messaging.md)
