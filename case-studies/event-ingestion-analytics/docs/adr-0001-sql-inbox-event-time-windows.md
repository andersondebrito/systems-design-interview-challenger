# ADR 0001 — Durable accept, inbox aggregation, and partition-local watermarks

- Status: accepted for this study module
- Date: 2026-12-29

## Context

A fictional analytics pipeline must accept synthetic events, aggregate them by event time, and survive at-least-once Kafka delivery. Lab L10 shows consumer dedup. Lab L12 shows tumbling windows, duplicates, and allowed lateness. Those labs do not prove this PostgreSQL and Kafka service.

## Decision

- `POST /api/v1/events` returns `202` only after the accepted row and outbox row commit in PostgreSQL. Kafka publish happens later. Broker acknowledgement is not the accept contract.
- Tenant comes from the authenticated synthetic client. A mismatched body tenant is rejected. A client tenant header is ignored.
- The Kafka key is the tenant id. Schema version is `1`. Payloads carry event id, tenant, type, and timestamps only.
- The consumer writes the inbox row and the aggregate or late quarantine in one SQL transaction, then acknowledges the Kafka offset. Auto-commit is off. Manual ack is used.
- Duplicate event ids are no-ops because of the inbox unique constraint.
- Windows are one-minute tumbling windows in UTC. Allowed lateness is two minutes. A late event is quarantined and counted. Closed windows are not updated.
- Watermarks are partition-local and persisted in PostgreSQL. Because the key is the tenant, one tenant stays on one partition. A global watermark would be the minimum across partitions and is not used here.
- Exactly-once across HTTP, Kafka, and PostgreSQL is not claimed.

## Consequences

- Accept can succeed while Kafka is down. Lag is the unpublished outbox count.
- A crash after SQL commit and before ack redelivers the event. The inbox makes the second apply a no-op.
- Partition-local watermarks can close a tenant window while another partition is idle. That is accepted because tenants do not share partitions.
- Recompute rebuilds aggregates from accepted events in a bounded window. It does not replay quarantined late events into closed windows.

## Alternatives considered

- Return `202` after Kafka `acks=all` only. Rejected because a broker outage would refuse durable local accept.
- Processing-time windows. Rejected because the study asks for event time.
- Update closed windows for late events. Rejected in favor of quarantine plus counters.

## Evidence

Local unit and integration commands are recorded in the module README after they run. Do not invent metrics.
