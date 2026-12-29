# Changelog

All notable changes to this code companion are recorded here.

The format follows Keep a Changelog. Status values are planned, not run, or tested.

## [Unreleased]

### Added

- Repository folder contract and bilingual index READMEs.
- Maven Wrapper 3.4.0 with Apache Maven 3.10.3.
- Root POM with Spring Boot 4.2.1 dependency management. The URL shortener, the distributed rate limiter, appointment reservations, the notification platform, the distributed job scheduler, private messaging, the social activity feed, product search, video delivery, e-commerce checkout, payment orchestration, the financial ledger, multi-tenant recruitment, ride dispatch, event ingestion analytics, vector databases, RAG, and the MCP agent are registered child modules.
- Engineering contract in `AGENTS.md`.
- CI workflow definitions for root verification, optional Java 25 compatibility, and integration tests.
- Evidence template and bootstrap evidence for 2026-12-28.
- Imported the existing L01–L14 companion labs into `labs/legacy/` without changing their source.
- Quarantined the unexecuted Spring recipe and preserved its original workflow as an illustrative file.
- Added a separate legacy-labs workflow that runs `bash run-tests.sh` from `labs/legacy`.
- Added bilingual theme indexes, a 12-week study roadmap, and templates for ADRs, failure drills, and load-test reports.
- Added the URL shortener case study with PostgreSQL, Redis, OpenAPI, and Testcontainers integration tests.
- Added the distributed rate limiter case study with Redis Lua token buckets, OpenAPI, and Testcontainers integration tests.
- Added the appointment reservations case study with PostgreSQL, a Kafka outbox, OpenAPI, and Testcontainers integration tests.
- Added the notification platform case study with PostgreSQL, a Kafka outbox, fake channel providers, OpenAPI, and Testcontainers integration tests.
- Added the distributed job scheduler case study with PostgreSQL claims, leases, sink fencing, OpenAPI, and Testcontainers integration tests.
- Added the private messaging case study with PostgreSQL sequences, keyset history, a Kafka delivery projection, OpenAPI, and Testcontainers integration tests.
- Added the social activity feed case study with a follow graph, hybrid fan-out, Redis first-page cache, OpenAPI, and Testcontainers integration tests.
- Added the product search case study with a PostgreSQL catalog, Kafka outbox, OpenSearch projection, OpenAPI, and Testcontainers integration tests.
- Added the video delivery case study with PostgreSQL metadata, a private S3-compatible store, signed upload and playback URLs, a simulated transcoder, OpenAPI, and Testcontainers integration tests.
- Added the e-commerce checkout case study with an orchestrated saga, isolated inventory and fake payment schemas, a Kafka outbox and inbox, OpenAPI, and Testcontainers integration tests.
- Added the payment orchestration case study with a fake provider, signed webhooks, a Kafka outbox and inbox, OpenAPI, and Testcontainers integration tests.
- Added the financial ledger case study with immutable double-entry journals, PostgreSQL constraints, keyset account history, OpenAPI, and Testcontainers integration tests.
- Added the multi-tenant recruitment case study with shared-schema tenant keys, pipeline transitions, optimistic versions, a Kafka outbox, OpenAPI, and Testcontainers integration tests.
- Added the ride dispatch case study with PostgreSQL assignment truth, a derived Redis geospatial index, offer leases, OpenAPI, and Testcontainers integration tests.
- Added the event ingestion analytics case study with durable PostgreSQL accept, a Kafka outbox, event-time tumbling windows, a consumer inbox, OpenAPI, and Testcontainers integration tests.
- Added the vector databases module with PostgreSQL pgvector, a deterministic local embedding fixture, ACL-filtered exact and hybrid retrieval, OpenAPI, and Testcontainers integration tests.
- Added the RAG module with a synthetic knowledge base, pgvector retrieval, grounded citations, abstention, a deterministic extractive stub, OpenAPI, and Testcontainers integration tests.
- Added the MCP agent module with a fake deterministic planner, official stdio MCP tools, an independent approval gate, OpenAPI, and Testcontainers integration tests.
- Added a local Docker guide, URL shortener Kubernetes example manifests, conservative benchmark scripts, and `docs/evidence/verification-matrix.md` from the 2026-12-29 repository audit. Image builds, cluster deploy, measured benchmarks, scanners, and external CI remain NOT RUN or FAIL as recorded.

### Fixed

- GitHub Actions unit and integration artifact names now replace invalid characters such as `/` in module paths, so report uploads can succeed. External CI remains NOT RUN.
- E-commerce checkout fake charges and inventory reservations now tolerate concurrent retries of the same stable step id.

### Status

- URL shortener: local unit PASS, 27 tests; local integration PASS, 7 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Distributed rate limiter: local unit PASS, 12 tests; local integration PASS, 6 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Appointment reservations: local unit PASS, 10 tests; local integration PASS, 7 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Notification platform: local unit PASS, 10 tests; local integration PASS, 7 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Distributed job scheduler: local unit PASS, 11 tests; local integration PASS, 7 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Private messaging: local unit PASS, 9 tests; local integration PASS, 8 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Social activity feed: local unit PASS, 9 tests; local integration PASS, 10 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Product search: local unit PASS, 9 tests; local integration PASS, 7 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Video delivery: local unit PASS, 9 tests; local integration PASS, 5 tests. External CI NOT RUN. Java 25 module check NOT RUN. Actual FFmpeg NOT RUN.
- E-commerce checkout: local unit PASS, 10 tests; local integration PASS, 9 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Payment orchestration: local unit PASS, 10 tests; local integration PASS, 8 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Financial ledger: local unit PASS, 6 tests; local integration PASS, 9 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Multi-tenant recruitment: local unit PASS, 6 tests; local integration PASS, 9 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Ride dispatch: local unit PASS, 10 tests; local integration PASS, 6 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Event ingestion analytics: local unit PASS, 11 tests; local integration PASS, 11 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Vector databases: local unit PASS, 9 tests; local integration PASS, 8 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- RAG: local unit PASS, 11 tests; local integration PASS, 9 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- MCP agent: local unit PASS, 15 tests; local integration PASS, 6 tests. External CI NOT RUN. Java 25 module check NOT RUN.
- Other application modules: planned, NOT RUN.
- Legacy local models: local PASS on 2026-12-28, 17 Java / 8 SQLite / 6 Python. External CI NOT RUN.
- Spring recipe: NOT RUN.
- Source-code license: pending owner confirmation.
