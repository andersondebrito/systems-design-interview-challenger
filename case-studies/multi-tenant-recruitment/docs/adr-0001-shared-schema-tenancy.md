# ADR 0001 — Shared schema with tenant_id keys

- Status: accepted for this study module
- Date: 2026-12-29

## Context

A fictional recruitment workflow must keep two synthetic tenants isolated, enforce a pipeline, and survive concurrent status edits. Lab L04 shows an allocated quota. Labs L09 and L10 show outbox and consumer dedup. Lab L11 shows keyset pagination. Those labs do not prove this PostgreSQL and Kafka service.

## Decision

This module uses one PostgreSQL schema.

- `tenant_id` is part of primary keys, foreign keys, and indexes.
- Composite foreign keys stop an application from pointing at another tenant's job or candidate.
- Every application query filters by the tenant derived from the authenticated membership.
- A client tenant header is ignored.
- Optimistic `version` plus `If-Match` rejects stale concurrent edits.
- History and outbox rows commit with the status change.
- Per-tenant quota is stored on `tenants` and checked under a tenant row lock.

PostgreSQL row-level security was not enabled. If RLS were chosen, the application role would have to be a non-superuser, pooled connections would have to reset `app.tenant_id` on checkout, and tests would have to prove that a superuser or table owner cannot silently bypass the policy. Those controls are out of scope for this increment.

## Consequences

- Isolation depends on every query including `tenant_id`. A missed filter is an IDOR.
- A noisy neighbor can still consume shared CPU, connections, and disk. The quota bounds application count, not query cost.
- Schema-per-tenant or database-per-tenant would isolate catalogs and backups at the cost of migrations and connection fan-out. That trade-off is recorded here and not implemented.

## Alternatives considered

- Schema per tenant. Rejected for this study because Flyway and local Compose would multiply schemas without adding a new invariant beyond `tenant_id`.
- Database per tenant. Rejected for the same operational cost.
- RLS as the only control. Rejected until app-role, pool-reset, and superuser-bypass tests exist.

## Evidence

Local unit and integration commands are recorded in the module README after they run. Do not invent metrics.

## Sources

PostgreSQL composite foreign keys and `FOR UPDATE` are the intended mechanisms. Official pages were not re-fetched for this ADR.
