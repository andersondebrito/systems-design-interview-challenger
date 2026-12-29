# Study roadmap

Twelve weeks of practice for the code companion. Chapter ranges below are the study correlation for this repository. This file does not reproduce book chapters, figures, or exercises.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

| Range | Focus |
| --- | --- |
| 1–7 | Requirements, API, capacity |
| 8–13 | Distributed reliability |
| 14–19 | Data |
| 20–25 | Events |
| 26–30 | Java and testing |
| 31–36 | Cloud, security, operations |
| 37–51 | Case studies |
| 52–55 | Interview drills |
| 56–62 | Advanced APIs, DDD, sharding, AI, capstone |

Theme indexes hold the prerequisite, checklist, lab links, independent exercise, and trade-off. Do not copy lab source into a theme folder.

## Status words

| Word | Meaning |
| --- | --- |
| planned | Directory or module is not implemented |
| unit-tested | Module unit verification passed locally |
| integration-tested | Module `-Pintegration` verification passed locally |
| blocked | A required gate failed or was not run |
| PASS | A recorded command succeeded |
| FAIL | A recorded command failed |
| NOT RUN | The command was not executed |

A folder or test file is not a pass. Benchmark numbers stay blank until a real run is recorded. See [evidence conventions](../evidence/STATUS.md).

## Weeks

### Week 1 — Chapters 1–7

- Theme: [fundamentals](../../fundamentals/README.md)
- Practice: write one API sketch with units for arrival rate, latency, and in-flight work. Do the Little's law exercise in that index.
- Review: every number has a unit; the error shape is named; the SLO is marked hypothetical.

### Week 2 — Chapters 8–13

- Theme: [distributed systems](../../distributed-systems/README.md)
- Practice: quorum scenario and fencing from L05 in [labs/legacy/Labs.java](../../labs/legacy/Labs.java).
- Review: you can say what a minority partition may not do, and why a timeout is not a proof of no side effect.

### Week 3 — Chapters 14–19, transactions

- Theme: [databases](../../databases/README.md)
- Practice: name one isolation anomaly and the PostgreSQL 18 level that prevents it. Use the versioned docs linked there.
- Review: the claim cites PostgreSQL 18, not `/docs/current/`.

### Week 4 — Chapters 14–19, cache and search

- Themes: [Redis](../../redis/README.md), [OpenSearch](../../opensearch/README.md)
- Practice: cache stampede exercise and ACL-before-top-k exercise.
- Review: Redis is not treated as the source of truth unless you say so. Search is a projection.

### Week 5 — Chapters 20–25

- Theme: [Kafka](../../kafka/README.md)
- Practice: L09 and L10 in [labs/legacy/sql_labs.py](../../labs/legacy/sql_labs.py). Complete the outbox crash-before-mark exercise.
- Review: delivery is at-least-once; the consumer dedup key is named.

### Week 6 — Chapters 26–30

- Theme: [Java](../../java/README.md)
- Practice: L07 and L08. Write the bounded-concurrency test without `Thread.sleep`.
- Review: queues and permits are bounded; the failure path releases the permit.

### Week 7 — Chapters 31–36

- Themes: [Spring Boot](../../spring-boot/README.md), [Docker](../../docker/README.md), [Kubernetes](../../kubernetes/README.md)
- Practice: reservation route with timeout and retry budget; probe rewrite in the Kubernetes index.
- Review: bind is loopback; probes do not restart a healthy process because a dependency is down.

### Week 8 — Chapters 37–43

- Theme: case studies
- Practice: run the [URL shortener](../../case-studies/url-shortener/README.md), the [distributed rate limiter](../../case-studies/distributed-rate-limiter/README.md), the [notification platform](../../case-studies/notification-platform/README.md), the [distributed job scheduler](../../case-studies/distributed-job-scheduler/README.md), [private messaging](../../case-studies/private-messaging/README.md), the [social activity feed](../../case-studies/social-activity-feed/README.md), and [product search](../../case-studies/product-search/README.md). Write each data owner, consistency need, and failure drill. Remaining unimplemented cases stay planned.
- Review: the case is not started from the quarantined Spring recipe.

### Week 9 — Chapters 44–51

- Theme: case studies
- Practice: run [appointment reservations](../../case-studies/appointment-reservations/README.md), [video delivery](../../case-studies/video-delivery/README.md), [e-commerce checkout](../../case-studies/ecommerce-checkout/README.md), [payment orchestration](../../case-studies/payment-orchestration/README.md), the [financial ledger](../../case-studies/financial-ledger/README.md), [multi-tenant recruitment](../../case-studies/multi-tenant-recruitment/README.md), [ride dispatch](../../case-studies/ride-dispatch/README.md), and [event ingestion analytics](../../case-studies/event-ingestion-analytics/README.md). Add a threat model using the four questions in the [OWASP threat modeling page](https://owasp.org/www-community/Threat_Modeling) (verified 2026-12-28).
- Review: threats name a mitigation or an explicit acceptance. No secrets are stored in the notes.

### Week 10 — Chapters 52–55

- Theme: interview drills
- Practice: 45 minutes on paper for one system: requirements, API, data model, one failure, one number with units.
- Review: another person can find the invariant and the thing you refused to build.

### Week 11 — Chapters 56–59

- Themes: [design patterns](../../design-patterns/README.md), databases sharding notes
- Practice: dual write versus outbox exercise. Sketch a shard key and the query that would have to scan every shard.
- Review: the pattern removes a named failure. The shard key matches the access path.

### Week 12 — Chapters 60–62

- Themes: [artificial intelligence](../../artificial-intelligence/README.md), capstone
- Practice: L13 and L14. Run [vector databases](../../artificial-intelligence/vector-databases/README.md), [RAG](../../artificial-intelligence/rag/README.md), and the [MCP agent](../../artificial-intelligence/mcp/README.md). Write a capstone outline that reuses one existing lab and one implemented module. Do not invent benchmark numbers.
- Review: AI code stays in `vector-databases/`, `rag/`, or `mcp/`. Local models are not claimed as production retrieval.

## Existing labs

The L01–L14 map is [labs/README.md](../../labs/README.md). Local execution evidence is [2026-12-28-legacy-labs.md](../evidence/2026-12-28-legacy-labs.md). The 2026-12-29 audit re-ran the same script and recorded PASS. External CI for that workflow is NOT RUN.

## Templates

- [ADR template](../adrs/TEMPLATE.md)
- [Failure drill](../templates/failure-drill.md)
- [Load-test report](../templates/load-test-report.md)
- [Diagram index](../diagrams/README.md)
