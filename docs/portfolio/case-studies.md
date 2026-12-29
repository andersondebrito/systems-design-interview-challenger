# Case-study portfolio

Concise original summaries. Full runbooks stay in each module README. Evidence: [verification matrix](../evidence/verification-matrix.md).

Portuguese: [case-studies.pt-BR.md](case-studies.pt-BR.md)

## URL shortener

Path: [case-studies/url-shortener](../../case-studies/url-shortener/README.md). Chapters 37, 5, 10, 17. Status: integration-tested, 27 unit / 7 IT.

PostgreSQL owns links. Redis is a cache. Redirects fall back to the database. Sequential IDs were rejected because they are easy to enumerate.

Constraint: authenticated open redirector. Do not publish it on a trusted host without an abuse review. The 2026-12-29 audit recorded create returning HTTP 500 when PostgreSQL was down.

Questions:
1. Which store is the source of truth for a redirect after Redis is stopped?
2. Why is `Cache-Control: private, no-store` used on `GET /r/{code}`?
3. What should readiness return when PostgreSQL is unreachable?

Failure drill: [Redis unavailable](../../case-studies/url-shortener/docs/failure-drill.md). Redirect stayed 302 from the database.

```mermaid
flowchart LR
  Client --> API
  API --> PG[(PostgreSQL)]
  API --> Redis[(Redis cache)]
```

## Distributed rate limiter

Path: [case-studies/distributed-rate-limiter](../../case-studies/distributed-rate-limiter/README.md). Chapters 38, 12, 13, 27. Status: integration-tested, 12 / 6.

Redis Lua owns the shared token bucket. An in-process counter was rejected because two instances would not share the budget.

Constraint: fail-closed is the default. Fail-open exists only on the explicit low-risk path.

Questions:
1. Why must the token update be atomic in Redis?
2. When is fail-open acceptable?
3. What does a Redis outage return on a fail-closed route?

Failure drill: [Redis unavailable](../../case-studies/distributed-rate-limiter/docs/failure-drill.md). Fail-closed returned 503.

## Appointment reservations

Path: [case-studies/appointment-reservations](../../case-studies/appointment-reservations/README.md). Chapters 46, 7, 14, 23, 28. Status: integration-tested, 10 / 7.

PostgreSQL owns slots and holds. Kafka carries the outbox. Last-write-wins was rejected because two holds could confirm the same slot.

Constraint: a foreign reader is denied. The audit recorded slot list returning HTTP 500 when PostgreSQL was down.

Questions:
1. Which constraint prevents two confirmed holds on one slot?
2. Why can a hold succeed while Kafka is paused?
3. How is idempotency tied to the caller?

Failure drill: [Kafka unavailable](../../case-studies/appointment-reservations/docs/failure-drill.md). Hold stayed 201 and the outbox drained after unpause.

## Notification platform

Path: [case-studies/notification-platform](../../case-studies/notification-platform/README.md). Chapters 39, 21, 22, 23. Status: integration-tested, 10 / 7.

PostgreSQL owns commands and attempts. Fake providers stand in for email and SMS. Sending inside the HTTP request was rejected because a provider timeout would lose the accept.

Constraint: synthetic `example.test` recipients only. No real provider is configured.

Questions:
1. What is stored before the HTTP accept returns?
2. How does the consumer inbox stop a duplicate send?
3. What happens to unpublished outbox rows while Kafka is paused?

Failure drill: [Kafka unavailable after accept](../../case-studies/notification-platform/docs/failure-drill.md). Accept stayed 202 and later reached SENT.

## Distributed job scheduler

Path: [case-studies/distributed-job-scheduler](../../case-studies/distributed-job-scheduler/README.md). Chapters 40, 11, 12, 27. Status: integration-tested, 11 / 7.

PostgreSQL owns schedules, leases, and fencing. A process-local timer was rejected because a second worker could run the same due job.

Constraint: domain line coverage was the lowest of the 18 modules at 81.6% on 2026-12-29.

Questions:
1. What does a lease expire without proving?
2. Why is a fencing generation stored with the effect?
3. What should workers do while PostgreSQL is paused?

Failure drill: [PostgreSQL unavailable during due work](../../case-studies/distributed-job-scheduler/docs/failure-drill.md). After unpause, a due report reached SUCCEEDED once.

## Private messaging

Path: [case-studies/private-messaging](../../case-studies/private-messaging/README.md). Chapters 41, 5, 21, 22, 33. Status: integration-tested, 9 / 8.

PostgreSQL owns conversation sequences and history. Kafka updates the delivery projection. Offset pagination was rejected because inserts would skip or repeat messages.

Constraint: only the two conversation members may read history.

Questions:
1. Why is the conversation sequence assigned in the database?
2. What does PERSISTED mean while Kafka is paused?
3. How does keyset history stay stable?

Failure drill: [Kafka unavailable after persist](../../case-studies/private-messaging/docs/failure-drill.md). Send stayed 201 PERSISTED and later showed DELIVERED.

## Social activity feed

Path: [case-studies/social-activity-feed](../../case-studies/social-activity-feed/README.md). Chapters 42, 10, 16, 17, 22. Status: integration-tested, 9 / 10.

PostgreSQL owns the follow graph and inbox. Redis caches the first page. Fan-out on read for every follower was rejected for this study because the write path already records the follow set.

Constraint: Redis is not the source of truth. A cache miss rebuilds from PostgreSQL.

Questions:
1. When does a celebrity write skip full fan-out?
2. What can a stale Redis page show?
3. Why can create succeed while Kafka is paused?

Failure drill: [Kafka unavailable after create](../../case-studies/social-activity-feed/docs/failure-drill.md). The follower feed lagged until unpause.

## Product search

Path: [case-studies/product-search](../../case-studies/product-search/README.md). Chapters 43, 18, 19, 22. Status: integration-tested, 9 / 7.

PostgreSQL owns the catalog. OpenSearch is a projection. Searching only the index was rejected because a paused cluster would hide the write.

Constraint: search returns 503 while OpenSearch is down. Reindex rebuilds from PostgreSQL.

Questions:
1. Which store can recreate the index?
2. Why is ACL or tenant filtering applied before ranking if that rule exists?
3. What does a PIT cursor protect?

Failure drill: [OpenSearch unavailable after create](../../case-studies/product-search/docs/failure-drill.md). Create stayed 201 and search returned 503.

## Video delivery

Path: [case-studies/video-delivery](../../case-studies/video-delivery/README.md). Chapters 44, 4, 18, 32. Status: integration-tested, 9 / 5.

PostgreSQL owns metadata. Silo stores objects. Serving bytes through the API was rejected so signed URLs can expire.

Constraint: FFmpeg is not used. The transcoder is simulated. Image builds remain NOT RUN.

Questions:
1. Why can metadata stay readable while the object store is paused?
2. What does a signed URL authorize?
3. Which step is simulated rather than a real encode?

Failure drill: [object store unavailable](../../case-studies/video-delivery/docs/failure-drill.md). Metadata stayed readable; object download timed out.

## E-commerce checkout

Path: [case-studies/ecommerce-checkout](../../case-studies/ecommerce-checkout/README.md). Chapters 45, 20, 23, 24. Status: integration-tested, 10 / 9.

An orchestrated saga owns checkout state. Inventory and the fake payment provider use isolated schemas. A distributed two-phase commit was rejected for this study.

Constraint: payment is fake. Concurrent retries of the same step id must not double-charge.

Questions:
1. Which step is compensated if payment fails?
2. Why is the inventory schema isolated?
3. How does the inbox stop a duplicate saga event?

Failure drill: [Kafka pause during checkout](../../case-studies/ecommerce-checkout/docs/failure-drill.md). Create stayed 201 NEW while Kafka was paused.

## Payment orchestration

Path: [case-studies/payment-orchestration](../../case-studies/payment-orchestration/README.md). Chapters 47, 5, 22, 23, 24. Status: integration-tested, 10 / 8.

PostgreSQL owns payment state. The provider is fake. Trusting an unsigned webhook was rejected.

Constraint: HMAC uses `PAYMENT_WEBHOOK_SECRET`. No real card data is stored. First integration runs failed on concurrent capture and were fixed before the passing run.

Questions:
1. Why is the webhook timestamp checked?
2. What happens to a reordered callback?
3. How is a duplicate callback id ignored?

Failure drill: [Kafka pause during payment create](../../case-studies/payment-orchestration/docs/failure-drill.md). Create stayed 201 AUTHORIZED while Kafka was paused.

## Financial ledger

Path: [case-studies/financial-ledger](../../case-studies/financial-ledger/README.md). Chapters 48, 14, 15, 19. Status: integration-tested, 6 / 9.

PostgreSQL owns immutable journals. Updating a posted balance in place was rejected because history would disappear.

Constraint: every journal must balance. This is an educational ledger, not a bank.

Questions:
1. Why are posted journals immutable?
2. Which lock or constraint stops a concurrent overdraft?
3. What should readiness do while PostgreSQL is paused?

Failure drill: [PostgreSQL pause during a journal post](../../case-studies/financial-ledger/docs/failure-drill.md).

## Multi-tenant recruitment

Path: [case-studies/multi-tenant-recruitment](../../case-studies/multi-tenant-recruitment/README.md). Chapters 49, 20, 33, 56, 57. Status: integration-tested, 6 / 9.

PostgreSQL owns jobs and candidates with tenant keys. A client-supplied tenant header is not trusted. Cross-tenant reads were rejected.

Constraint: synthetic tenants only. No automated ranking.

Questions:
1. Where is the tenant taken from?
2. What does a foreign tenant read return?
3. Why is an optimistic version stored on the pipeline row?

Failure drill: [Kafka pause during job create](../../case-studies/multi-tenant-recruitment/docs/failure-drill.md). Create still succeeded and left an unpublished outbox row.

## Ride dispatch

Path: [case-studies/ride-dispatch](../../case-studies/ride-dispatch/README.md). Chapters 50, 10, 12, 17, 32. Status: integration-tested, 10 / 6.

PostgreSQL owns assignment. Redis is a derived geospatial index. Treating Redis as the assignment store was rejected.

Constraint: an offer lease fences a stale accept. Nearby search can fall back to bounded SQL.

Questions:
1. Which store decides who is assigned?
2. What happens to nearby search when Redis is stopped?
3. Why is a location sequence checked?

Failure drill: [Redis unavailable during nearby search](../../case-studies/ride-dispatch/docs/failure-drill.md). Create still offered a driver from SQL fallback.

## Event ingestion analytics

Path: [case-studies/event-ingestion-analytics](../../case-studies/event-ingestion-analytics/README.md). Chapters 51, 21, 22, 27, 35. Status: integration-tested, 11 / 11.

PostgreSQL owns durable accept and aggregates. Kafka carries the outbox. Committing the offset before the inbox write was rejected.

Constraint: a tenant mismatch returns 403. The audit recorded accept returning HTTP 500 when PostgreSQL was down.

Questions:
1. Why is accept durable before Kafka publish?
2. How is a duplicate event id handled?
3. What happens to invalid JSON?

Failure drill: [Kafka unavailable after durable accept](../../case-studies/event-ingestion-analytics/docs/failure-drill.md). Accept stayed 202 and unpublished drained after Kafka returned.
