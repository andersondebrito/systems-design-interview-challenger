# Kafka

Study index for chapters 20–25. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Events, keys, ordering, retries, and consumer dedup. The pinned image is `apache/kafka:4.4.0`. Canonical Kafka usage lives in the reservations, notification, private messaging, social activity feed, product search, e-commerce checkout, payment orchestration, multi-tenant recruitment, and event ingestion analytics case studies linked below. This folder stays an index.

## Prerequisite

Databases and distributed systems.

## Concept checklist

- Define event schema, version, event ID, and partition key.
- Assume at-least-once delivery across the broker boundary.
- Deduplicate durably in the consumer.
- Document retry, backoff, and the terminal failure path.
- Do not claim exactly-once from the broker alone.

## Labs and projects

- Labs: L09 and L10 in [labs/legacy/sql_labs.py](../labs/legacy/sql_labs.py). L12 event-time windows in [labs/legacy/Labs.java](../labs/legacy/Labs.java). These are local models, not a Kafka cluster.
- Projects: Appointment reservations publish a transactional outbox to Kafka and deduplicate in a consumer inbox: [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.md). The notification platform publishes accepted commands and deduplicates delivery events: [case-studies/notification-platform](../case-studies/notification-platform/README.md). Private messaging publishes `message.persisted` keyed by conversation and deduplicates the delivery projection: [case-studies/private-messaging](../case-studies/private-messaging/README.md). The social activity feed publishes `post.created` keyed by author and deduplicates fan-out: [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.md). Product search publishes `product.created`, `product.updated`, and `product.deleted` keyed by product id and deduplicates the indexer: [case-studies/product-search](../case-studies/product-search/README.md). Video delivery keeps a PostgreSQL outbox in process and does not use Kafka: [case-studies/video-delivery](../case-studies/video-delivery/README.md). E-commerce checkout publishes checkout events keyed by checkout id and deduplicates the saga inbox: [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.md). Payment orchestration publishes payment events keyed by payment id and deduplicates the inbox: [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.md). Multi-tenant recruitment publishes `application.status_changed` keyed by tenant and application and deduplicates the notification inbox: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md). Ride dispatch ignores stale and duplicate location sequences and does not use Kafka: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md). Event ingestion analytics accepts synthetic events, publishes `analytics.events` keyed by tenant, and aggregates event-time windows after an inbox check: [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.md). L09 and L10 remain SQLite models, not those services. L12 remains an educational event-time model.

## Independent exercise

A reservation commits and the process dies before the outbox row is marked sent. The relay restarts and publishes again. Write the consumer rule that makes the second delivery a no-op, and the field that must be unique.

## Trade-off or error scenario

Ordering per key is enough for one seat or one account. Global ordering across a topic costs throughput and is rarely the invariant.

## Sources

- [Apache Kafka documentation](https://kafka.apache.org/documentation/) — verified 2026-12-28. The page footer records the 4.4 documentation line. Partition order is guaranteed for one partition, not across partitions.

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
