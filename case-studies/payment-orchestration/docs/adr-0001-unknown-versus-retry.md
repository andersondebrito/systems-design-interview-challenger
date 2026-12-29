# ADR 0001 — UNKNOWN versus blind retry

- Status: accepted for this study module
- Date: 2026-12-29

## Context

A fake provider can accept an authorize, capture, or refund and then lose the response. Labs L06, L09, and L10 illustrate payment ambiguity, a transactional outbox, and consumer dedup. They do not prove this service.

## Decision

This module treats a timeout after acceptance as `UNKNOWN`.

- Provider operations use a stable key and persist independently of the caller transaction.
- The payment row stores attempts, version, captured amount, and refunded amount.
- Reconciliation looks up provider status and applies the result once.
- Duplicate signed callbacks are recorded in `webhook_receipts` and do not apply twice.
- Kafka delivery is at-least-once. The inbox deduplicates by event ID.

Blind retry of the same provider call was rejected. A second authorize after a lost response could hide a successful remote effect or create a second effect if the provider key were not stable.

## Consequences

- Callers see `202` and `UNKNOWN` instead of a guessed success.
- Reviewers own the reconcile route.
- Fake provider effect counts are local evidence only.

## Alternatives considered

- Immediate retry with a new provider key. Rejected because it can double-apply.
- Marking the payment failed on timeout. Rejected because the provider may have accepted.
