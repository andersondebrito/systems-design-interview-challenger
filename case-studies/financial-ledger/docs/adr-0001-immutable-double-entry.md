# ADR 0001 — Immutable double-entry with a locked balance projection

- Status: accepted for this study module
- Date: 2026-12-29

## Context

An educational ledger must keep posted history immutable, keep each journal balanced, and keep concurrent transfers from losing updates. Lab L07 shows an in-memory transfer with overflow checks. Lab L11 shows keyset pagination. Those labs do not prove this PostgreSQL service.

## Decision

This module stores signed integer minor units and requires each journal to sum to zero.

- Posted journals, entries, and audit rows cannot be updated or deleted.
- Correction is a compensating reversal journal. A journal reverses once.
- Accounts lock in sorted id order. The balance projection updates in the same transaction as the journal insert.
- A deferred constraint trigger rejects unbalanced entry sets at commit.
- Reconciliation compares the projection to the sum of entries.
- Idempotency is principal, action, key, and payload hash. Source ids are unique.

Mutable posted rows were rejected because a later edit would hide the original transfer. Serializable retries without row locks were not chosen for this module; deterministic `FOR UPDATE` order is the concurrency strategy.

## Consequences

- Callers reverse a mistake. They do not rewrite history.
- `CASH` cannot go negative. `EQUITY` may, so a synthetic source can fund cash.
- The projection can drift only if someone mutates `account_balances` outside the application. Reconciliation reports that mismatch.
- There is no event bus. The audit log is the durable operational record.

## Alternatives considered

- Store only entries and compute every balance on read. Rejected for this study because the prompt asked for an optional projection updated in the same transaction, plus a reconciliation query.
- Allow in-place correction of a posted amount. Rejected because it breaks immutability.

## Evidence

Local unit and integration commands are recorded in the module README after they run. Do not invent metrics.

## Sources

PostgreSQL 18 constraint triggers and `FOR UPDATE` are the intended mechanisms. Official pages were not re-fetched for this ADR.
