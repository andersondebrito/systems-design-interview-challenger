# Failure drill — Kafka unavailable after durable accept

- Date: 2026-12-29
- Module: `case-studies/event-ingestion-analytics`
- Status: PASS. The local Compose drill stopped Kafka, accept still returned 202, diagnostics showed unpublished 1, and after Kafka returned unpublished fell to 0 and north `PAGE_VIEW` metrics showed count 1.

## Hypothesis

`POST /api/v1/events` still returns `202` while Kafka is stopped, because accept commits PostgreSQL first. The unpublished outbox count rises. After Kafka returns, the relay publishes and the worker aggregates.

## Setup

Local Compose PostgreSQL on `127.0.0.1:5445` and Kafka on `127.0.0.1:9096`. Synthetic producer `producer-north`.

## Injection

Stop the Compose Kafka container after the service is healthy. Post one synthetic event. Then start Kafka again and wait for the unpublished count to fall.

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Accept returns 202 while Kafka is down | Local Compose drill returned 202 |
| Diagnostics show unpublished lag | Diagnostics showed unpublished 1 |
| After Kafka returns, metrics show the event | North `PAGE_VIEW` count was 1 |

## Observation

- accept of `bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb` returned 202
- diagnostics during the outage reported unpublished 1 and inboxRows 1
- after Kafka returned, diagnostics reported unpublished 0 and inboxRows 2
- north `PAGE_VIEW` metrics showed window count 1

## Rollback

Start Kafka again. Confirm `GET /api/v1/ops/diagnostics` unpublished count returns to 0.

## Evidence

[docs/evidence/2026-12-29-event-ingestion-analytics.md](../../../docs/evidence/2026-12-29-event-ingestion-analytics.md)
