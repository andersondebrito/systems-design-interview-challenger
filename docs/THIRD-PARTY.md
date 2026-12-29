# Third-party licenses

This file records third-party components used or pinned by the registered modules. It is not a complete transitive bill of materials.

Do not redistribute proprietary assets. Book text, cover art, and unpublished manuscript material are not part of this repository.

| Component | Version | License | Notes |
| --- | --- | --- | --- |
| Apache Maven | 3.10.3 | Apache License 2.0 | Downloaded by the Maven Wrapper |
| Apache Maven Wrapper | 3.4.0 | Apache License 2.0 | `mvnw`, `mvnw.cmd`, `.mvn/wrapper/` |
| Spring Boot BOM | 4.2.1 | Apache License 2.0 | Imported dependency management; consumed by all 18 registered modules |
| JUnit Jupiter | 6.1.3 | Eclipse Public License 2.0 | Managed by Spring Boot 4.2.1 |
| Mockito | 5.24.0 | MIT | Managed by Spring Boot 4.2.1 |
| Testcontainers | 2.0.5 | MIT | Managed by Spring Boot 4.2.1; used by `-Pintegration` |
| JaCoCo Maven Plugin | 0.8.16 | Eclipse Public License 2.0 | Coverage tooling |
| springdoc-openapi | 3.3.1 | Apache License 2.0 | OpenAPI UI and spec for the registered HTTP modules |
| Eclipse Temurin container image | 21.0.13.1_2 | GPL-2.0 with Classpath Exception | Runtime image pin in every registered module Dockerfile. Image builds NOT RUN |
| PostgreSQL container image | 18.7 | PostgreSQL License | Compose pin for modules that store relational state, including payment orchestration, the financial ledger, multi-tenant recruitment, ride dispatch, event ingestion analytics, and the MCP agent |
| pgvector container image | 1.0.0-pg18 | PostgreSQL License for PostgreSQL; pgvector license as published by the image | Compose pin `pgvector/pgvector:1.0.0-pg18` for vector databases and RAG |
| MCP Java SDK | 2.2.1 | MIT | Official `io.modelcontextprotocol.sdk:mcp` and `mcp-bom` pin for the MCP agent |
| Redis container image | 8.10.5 | RSALv2 or SSPLv1 or AGPLv3 (Redis Open Source 8+) | Compose pin for the URL shortener, rate limiter, social activity feed, and ride dispatch. Source: https://redis.io/legal/licenses/ |
| Apache Kafka container image | 4.4.0 | Apache License 2.0 | Compose pin for appointment reservations, notifications, private messaging, social feed, product search, checkout, payment orchestration, multi-tenant recruitment, and event ingestion analytics |
| OpenSearch container image | 3.10.1 | Apache License 2.0 | Compose pin for product search |
| OpenSearch Java client | 3.10.0 | Apache License 2.0 | `org.opensearch.client:opensearch-java` |
| OpenSearch Testcontainers | 4.1.1 | Apache License 2.0 | `org.opensearch:opensearch-testcontainers` |
| Silo container image | RELEASE.2026-12-16T00-00-00Z | GNU AGPLv3 | Local S3-compatible pin `pgsty/silo:RELEASE.2026-12-16T00-00-00Z` for video delivery |
| AWS SDK for Java S3 | 2.61.7 | Apache License 2.0 | `software.amazon.awssdk:s3` and `url-connection-client` for video delivery |
| Testcontainers MinIO | 2.0.5 | MIT | Used with the Silo image as a compatible substitute |

When a module adds a dependency or image, update this table with the exact version and license.

Original source code in this repository is licensed under the Apache License 2.0. See [LICENSE](../LICENSE) and [license-decision.md](license-decision.md). The book and cover are not covered by that license.
