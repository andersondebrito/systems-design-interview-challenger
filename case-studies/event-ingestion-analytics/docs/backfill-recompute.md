# Backfill and recompute runbook

This runbook is for the local study module only.

## When to recompute

Use recompute after a consumer bug, a restored database, or a bounded replay of accepted events. Do not treat Kafka retention as the source of truth. Accepted rows in PostgreSQL are the replay source.

## Restart persistence

Partition watermarks live in `partition_watermarks`. After a process restart the consumer reloads the stored watermark for that partition. Inbox rows prevent a second increment for the same event id.

## Bounded recompute

1. Choose one tenant and a window of at most 24 hours.
2. Call `POST /api/v1/ops/recompute?tenant=tenant-north&from=...&to=...` as `operator`.
3. The service deletes aggregates in that window and recounts accepted events whose `occurred_at` falls in `[from, to)`.
4. The replay limit is 1,000 accepted events.
5. Late quarantined events stay quarantined. Recompute does not reopen the late-event policy.

## Retention

`POST /api/v1/ops/retention` deletes aggregates, inbox rows, late events, dead letters, published outbox rows, and accepted events older than seven days.

## What this does not do

- It does not claim exactly-once delivery.
- It does not rebuild from Kafka offsets alone.
- It does not merge partition watermarks into a global watermark.
