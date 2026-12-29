# Databases

Study index for chapters 14–19. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

SQL modeling, isolation, indexes, and pagination. The pinned local image for later modules is PostgreSQL 18.7. No database module is implemented here.

## Prerequisite

Fundamentals.

## Concept checklist

- Write explicit constraints and indexes. Do not let an ORM mutate schema.
- Choose an isolation level for the anomaly you must prevent.
- Use Flyway versioned migrations when a SQL module exists.
- Prefer keyset pagination for stable feeds. Offset pagination drifts when rows are inserted.
- Keep the transaction boundary around the invariant, including the outbox row when events are required.

## Labs and projects

- Labs: L09 outbox, L10 dedup, and L11 keyset pagination in [labs/legacy/sql_labs.py](../labs/legacy/sql_labs.py). Those tests use SQLite, not PostgreSQL.
- Projects: The URL shortener stores links in PostgreSQL with Flyway, constraints, and keyset pagination: [case-studies/url-shortener](../case-studies/url-shortener/README.md). Appointment reservations store slots, holds, idempotency, outbox, and inbox in PostgreSQL: [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.md). The notification platform stores commands, preferences, attempts, outbox, inbox, and dead letters in PostgreSQL: [case-studies/notification-platform](../case-studies/notification-platform/README.md). The distributed job scheduler stores schedules, runs, leases, fencing generations, and effects in PostgreSQL: [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.md). Private messaging stores conversations, sequences, keyset history, read watermarks, outbox, and inbox in PostgreSQL: [case-studies/private-messaging](../case-studies/private-messaging/README.md). The social activity feed stores follows, posts, inbox rows, fan-out jobs, outbox, and consumer inbox in PostgreSQL: [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.md). Product search stores accounts, products, idempotency, projection state, outbox, inbox, and dead letters in PostgreSQL: [case-studies/product-search](../case-studies/product-search/README.md). Video delivery stores asset metadata, idempotency, outbox, and processed jobs in PostgreSQL: [case-studies/video-delivery](../case-studies/video-delivery/README.md). E-commerce checkout stores order snapshots, inventory reservations, fake payment intents, saga steps, outbox, and inbox in PostgreSQL: [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.md). Payment orchestration stores payments, attempts, provider operations, idempotency, outbox, inbox, and webhook receipts in PostgreSQL: [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.md). The financial ledger stores immutable journals, signed entries, locked balance projections, and keyset account history in PostgreSQL: [case-studies/financial-ledger](../case-studies/financial-ledger/README.md). Multi-tenant recruitment stores shared-schema jobs, applications, history, audit, outbox, and inbox with `tenant_id` keys in PostgreSQL: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md). Ride dispatch stores drivers, locations, rides, and unique assignment indexes in PostgreSQL: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md). Event ingestion analytics stores accepted events, outbox, inbox, watermarks, and window aggregates in PostgreSQL: [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.md). Vector databases store documents, chunks, ACL arrays, and `vector(8)` embeddings in PostgreSQL with pgvector: [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.md). RAG stores knowledge documents, stable chunks, ACL arrays, and `vector(8)` embeddings in PostgreSQL with pgvector: [artificial-intelligence/rag](../artificial-intelligence/rag/README.md). The MCP agent stores synthetic tickets, actions, single-use approvals, and audit events in PostgreSQL: [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.md). A separate module under `databases/` is not planned as a second copy of that code.

## Independent exercise

A feed is ordered by `(created_at DESC, id DESC)`. A client reads the first page, then a newer row is inserted, then the client asks for the next page with the last seen key. Show why a keyset cursor does not repeat or skip the older rows, and name one case where the new row should appear only on a fresh first page.

## Trade-off or error scenario

Read Committed avoids dirty reads and still allows nonrepeatable reads. Serializable prevents serialization anomalies and can abort a transaction that must be retried.

## Sources

- [PostgreSQL 18 transaction isolation](https://www.postgresql.org/docs/18/transaction-iso.html) — verified 2026-12-28. This matches the pinned `postgres:18.7` image line. `/docs/current/` resolved to PostgreSQL 19 on the same day, so versioned 18 docs are the claim source.

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
