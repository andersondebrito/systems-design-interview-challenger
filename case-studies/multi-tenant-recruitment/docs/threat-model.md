# Threat model — multi-tenant recruitment

This is a local study model. It is not a production assessment.

## Assets

- Tenant-scoped jobs, applications, and history
- Immutable audit rows
- Outbox and inbox event IDs

## Trust boundaries

- HTTP Basic identifies a synthetic user.
- Membership and role come from PostgreSQL, not from a client header.
- Kafka is an at-least-once boundary. The inbox is the durable dedup record.

## Threats and controls

| Threat | Control |
| --- | --- |
| IDOR by guessing an application UUID | Lookup always includes membership `tenant_id`. Foreign rows return `404`. |
| Forged `X-Tenant-Id` | Header is ignored. |
| Cross-tenant foreign key | Composite `(tenant_id, job_id)` and `(tenant_id, candidate_id)` keys. |
| Recruiter hiring a candidate | Role check on the transition. |
| Lost update | `If-Match` version. Stale writes return `412`. History is written only for the winning version. |
| Duplicate application | Unique `(tenant_id, job_id, candidate_id)` plus idempotency key. |
| Audit rewrite | Trigger rejects update or delete of `audit_log`. |
| Duplicate notification | Inbox primary key on `event_id`. |
| PII leakage | Candidate codes only. Logs do not include request bodies. |

## Residual risk

A SQL injection or a missed tenant predicate in a future query would bypass isolation. RLS is not enabled. Shared-schema noisy neighbor is bounded only by the application quota.
