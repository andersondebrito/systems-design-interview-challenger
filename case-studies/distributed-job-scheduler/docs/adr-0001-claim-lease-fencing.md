# ADR 0001 — Database claim, lease, and sink fencing

- Status: accepted for the local study module
- Date: 2026-12-28

## Context

Two scheduler processes can wake at the same due time. An in-process `@Scheduled` method does not give cluster exclusivity. A worker can also die after writing an effect and before marking the run complete. L05 shows a fenced lease as an educational model. This service stores the lease and generation in PostgreSQL.

## Decision

- Due jobs and claimable runs are locked with `FOR UPDATE SKIP LOCKED` inside a transaction.
- A claim increments a monotonic fencing generation and writes `lease_owner` plus `lease_expires_at`.
- Heartbeats renew the lease only for the current owner and generation.
- The effect sink checks generation, worker ID, and lease expiry in the same transaction as the effect insert.
- Effects are unique per run ID, so a recovered worker can finish without a second side effect.
- `@Scheduled` only polls. It is not the exclusivity mechanism.
- Misfire defaults to coalesce. Catch-up is bounded per poll.
- Only `SYNTHETIC_REPORT` is allowlisted. Cron is not implemented.

## Consequences

- Clients poll run state. Create returns `ACTIVE`, not `SUCCEEDED`.
- Clock skew can expire a lease early. The sink still rejects the old generation.
- Database downtime stops claims. There is no in-memory fallback.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| In-process schedule annotation as the lock | Two processes would both fire |
| Lease without a sink check | An expired worker could still write |
| Exactly-once from the claim alone | A crash after the effect still needs an idempotent handler |

## Evidence

See [docs/evidence/2026-12-28-distributed-job-scheduler.md](../../../docs/evidence/2026-12-28-distributed-job-scheduler.md).
