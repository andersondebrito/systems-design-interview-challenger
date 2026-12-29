# ADR 0001 — Orchestration versus choreography

- Status: accepted for this study module
- Date: 2026-12-29

## Context

Checkout must reserve synthetic inventory, charge a fake payment provider, and compensate without double effects. Labs L06, L09, and L10 are educational models for payment ambiguity, a transactional outbox, and consumer dedup. They do not prove this service.

## Decision

This module is a modular monolith with an orchestrated saga.

- Checkout, inventory, and payment live in isolated PostgreSQL schemas.
- The orchestrator owns the state machine and stable step IDs.
- Each checkout state change writes an outbox row in the same local transaction.
- Kafka carries at-least-once events. The inbox deduplicates by event ID.
- Inventory reserve/release and fake charges are idempotent by those step IDs.

Choreography was rejected for this MVP. Independent inventory and payment consumers would still need a coordinator for compensation order, timeout, and ambiguous payment. Separate deployable services are not introduced until a later test shows a scaling or isolation reason.

## Consequences

- One process owns the workflow, which keeps the failure drill local.
- Kafka is not treated as exactly-once.
- Capture is irreversible in this MVP. Cancel after `COMPLETED` is rejected. Ambiguous payment goes to `RECONCILIATION_REQUIRED` and is never marked paid or voided automatically.
- Compensation is bounded: release inventory, and void only when lookup shows a captured payment that an operator has decided to reverse.

## Alternatives considered

- Choreographed events between three services: more moving parts than the current tests justify.
- Synchronous payment inside the HTTP request: hides relay crash and duplicate delivery.
