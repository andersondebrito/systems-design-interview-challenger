# Failure drill — Kafka unavailable

- Date: 2026-12-28
- Module: `case-studies/appointment-reservations`
- Status: PASS. The local Compose drill paused Kafka, a hold still returned 201, unpublished outbox rows remained, and after unpause the outbox drained and projections updated.

## Hypothesis

A hold commits while Kafka is paused. The outbox keeps unpublished rows. After Kafka returns, the relay publishes and the projection catches up.

## Setup

Local Compose PostgreSQL and Kafka on loopback. Synthetic clients only.

## Injection

Pause the Kafka container after the service is healthy.

## Observation

The Compose smoke paused `appointment-reservations-kafka-1` and observed:

- hold of slot `33333333-3333-3333-3333-333333333333` returned 201
- unpublished outbox count was 3
- after unpause, unpublished count became 0
- projections showed `CONFIRMED`, `HELD`, `HELD`, and `AVAILABLE`

`AppointmentReservationsIT.duplicateEventsDoNotRepeatProjectionAndCrashBeforeMarkRepublishes` injects a crash after publish and before mark, then republishes. The inbox keeps one row.

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Hold succeeds without Kafka | Local Compose drill returned 201 |
| Outbox remains unpublished during the pause | Unpublished count was 3 |
| Relay recovers after Kafka returns | Unpublished count became 0 and projections updated |

## Rollback

Unpause Kafka. The scheduled relay publishes remaining rows.

## Evidence

[docs/evidence/2026-12-28-appointment-reservations.md](../../../docs/evidence/2026-12-28-appointment-reservations.md)
