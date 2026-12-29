# Java

Study index for chapters 26–30. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Java 21 concurrency, resource bounds, and tests. The baseline JDK is 21. Java 25 is compatibility only.

## Prerequisite

Fundamentals.

## Concept checklist

- Bound thread pools, queues, request bodies, and timeouts.
- Inject a Clock. Do not sleep in tests.
- Use latches or barriers and a bounded await for concurrency tests.
- Keep domain invariants in the domain package once a module exists.
- Treat virtual threads as a scheduling tool, not as permission to create unbounded work.

## Labs and projects

- Labs: L07 atomic transfer and L08 bulkhead in [labs/legacy/Labs.java](../labs/legacy/Labs.java). Run with [labs/README.md](../labs/README.md).
- Projects: Planned Java module directory: `java/` currently holds only this index. The rate limiter concurrency test lives in [case-studies/distributed-rate-limiter](../case-studies/distributed-rate-limiter/README.md). The reservations parallel-hold test lives in [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.md). The job scheduler competing-claim test lives in [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.md). The private messaging concurrent-send test lives in [case-studies/private-messaging](../case-studies/private-messaging/README.md). The social activity feed concurrent follow and idempotent-post test lives in [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.md). The product search concurrent-create test lives in [case-studies/product-search](../case-studies/product-search/README.md). The video delivery concurrent-create test lives in [case-studies/video-delivery](../case-studies/video-delivery/README.md). The e-commerce checkout concurrent limited-stock test lives in [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.md). The payment orchestration concurrent capture and refund test lives in [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.md). The financial ledger concurrent transfer test lives in [case-studies/financial-ledger](../case-studies/financial-ledger/README.md). The multi-tenant recruitment concurrent status test lives in [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md). The ride dispatch concurrent create test lives in [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md). The event ingestion analytics concurrent duplicate-ingest test lives in [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.md). The vector databases concurrent source-id test lives in [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.md). The RAG concurrent source-id test lives in [artificial-intelligence/rag](../artificial-intelligence/rag/README.md). The MCP concurrent apply test lives in [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.md). L07 remains an educational in-memory transfer model. L08 remains an educational bulkhead model.

## Independent exercise

A handler accepts at most 32 concurrent reservations and rejects the rest immediately. Write the semaphore bound, the rejection status you would return, and the test that proves a failed task still releases its permit. Do not use Thread.sleep.

## Trade-off or error scenario

An unbounded queue hides overload until memory fails. A bounded queue fails fast and forces the caller to retry or shed load.

## Sources

- [JDK 21 documentation](https://docs.oracle.com/en/java/javase/21/) — verified 2026-12-28.
- Toolchain pins: [docs/adrs/0001-toolchain.md](../docs/adrs/0001-toolchain.md).

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
