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
- Prepared a public portfolio release candidate without publishing: bilingual root README status tables, `docs/portfolio/`, license decision notes, sanitized content-scan summary, clean-clone verification, and a manual owner checklist. Suggested version `v0.1.0` remains blocked.
- Confirmed the Apache License 2.0 for original source code only. Added `LICENSE`. The book, cover, and manuscript stay outside that license.
- Removed `LICENSE-PENDING.md` after the Apache License 2.0 decision.

### Fixed

- GitHub Actions unit and integration artifact names now replace invalid characters such as `/` in module paths, so report uploads can succeed. External CI remains NOT RUN.
- E-commerce checkout fake charges and inventory reservations now tolerate concurrent retries of the same stable step id.

### Status

- URL shortener: integration-tested, 27 unit / 7 IT. Local Java 25 unit PASS on 2026-12-29. External CI NOT RUN.
- Distributed rate limiter: integration-tested, 12 / 6. Local Java 25 unit PASS. External CI NOT RUN.
- Appointment reservations: integration-tested, 10 / 7. Local Java 25 unit PASS. External CI NOT RUN.
- Notification platform: integration-tested, 10 / 7. Local Java 25 unit PASS. External CI NOT RUN.
- Distributed job scheduler: integration-tested, 11 / 7. Local Java 25 unit PASS. External CI NOT RUN.
- Private messaging: integration-tested, 9 / 8. Local Java 25 unit PASS. External CI NOT RUN.
- Social activity feed: integration-tested, 9 / 10. Local Java 25 unit PASS. External CI NOT RUN.
- Product search: integration-tested, 9 / 7. Local Java 25 unit PASS. External CI NOT RUN.
- Video delivery: integration-tested, 9 / 5. Local Java 25 unit PASS. External CI NOT RUN. Actual FFmpeg NOT RUN.
- E-commerce checkout: integration-tested, 10 / 9. Local Java 25 unit PASS. External CI NOT RUN.
- Payment orchestration: integration-tested, 10 / 8. Local Java 25 unit PASS. External CI NOT RUN.
- Financial ledger: integration-tested, 6 / 9. Local Java 25 unit PASS. External CI NOT RUN.
- Multi-tenant recruitment: integration-tested, 6 / 9. Local Java 25 unit PASS. External CI NOT RUN.
- Ride dispatch: integration-tested, 10 / 6. Local Java 25 unit PASS. External CI NOT RUN.
- Event ingestion analytics: integration-tested, 11 / 11. Local Java 25 unit PASS. External CI NOT RUN.
- Vector databases: integration-tested, 9 / 8. Local Java 25 unit PASS. External CI NOT RUN.
- RAG: integration-tested, 11 / 9. Local Java 25 unit PASS. External CI NOT RUN.
- MCP agent: integration-tested, 15 / 6. Local Java 25 unit PASS. External CI NOT RUN.
- Other application modules: planned.
- Legacy local models: local PASS on 2026-12-29, 17 Java / 8 SQLite / 6 Python. External CI NOT RUN.
- Spring recipe: NOT RUN.
- Source-code license: Apache License 2.0 for original source code only. Public release still blocked on remaining gates.
- Known limitations: case-study DB-down paths can return HTTP 500; scanners, image builds, Kubernetes deploy, measured benchmarks, and external CI remain NOT RUN or FAIL as recorded.
