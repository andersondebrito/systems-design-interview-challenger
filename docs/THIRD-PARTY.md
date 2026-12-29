# Third-party licenses

This file records third-party components used or pinned by the bootstrap. It is not a complete bill of materials for future modules.

Do not redistribute proprietary assets. Book text, cover art, and unpublished manuscript material are not part of this repository.

| Component | Version | License | Notes |
| --- | --- | --- | --- |
| Apache Maven | 3.10.3 | Apache License 2.0 | Downloaded by the Maven Wrapper |
| Apache Maven Wrapper | 3.4.0 | Apache License 2.0 | `mvnw`, `mvnw.cmd`, `.mvn/wrapper/` |
| Spring Boot BOM | 4.2.1 | Apache License 2.0 | Imported dependency management; consumed by `case-studies/url-shortener`, `case-studies/distributed-rate-limiter`, `case-studies/appointment-reservations`, `case-studies/notification-platform`, `case-studies/distributed-job-scheduler`, `case-studies/private-messaging`, `case-studies/social-activity-feed`, `case-studies/product-search`, `case-studies/video-delivery`, and `case-studies/ecommerce-checkout` |
| JUnit Jupiter | 6.1.3 | Eclipse Public License 2.0 | Managed by Spring Boot 4.2.1; resolved locally to confirm the artifact exists |
| Mockito | 5.24.0 | MIT | Managed by Spring Boot 4.2.1 |
| Testcontainers | 2.0.5 | MIT | Managed by Spring Boot 4.2.1; used later by `-Pintegration` |
| JaCoCo Maven Plugin | 0.8.16 | Eclipse Public License 2.0 | Coverage tooling |
| springdoc-openapi | 3.3.1 | Apache License 2.0 | Pinned for future OpenAPI modules; not a Boot-managed artifact |
| Eclipse Temurin container image | 21.0.13.1_2 | GPL-2.0 with Classpath Exception | Runtime image pin for future Dockerfiles |
| PostgreSQL container image | 18.7 | PostgreSQL License | Local Compose pin for the URL shortener, appointment reservations, notification platform, distributed job scheduler, private messaging, social activity feed, product search, video delivery, e-commerce checkout, and the MCP agent |
| MCP Java SDK | 2.2.1 | MIT | Official `io.modelcontextprotocol.sdk:mcp` and `mcp-bom` pin for the MCP agent stdio server and client |
| Redis container image | 8.10.5 | RSALv2 or SSPLv1 or AGPLv3 (Redis Open Source 8+) | Local Compose pin for the URL shortener, the rate limiter, and the social activity feed. Source: https://redis.io/legal/licenses/ |
| Apache Kafka container image | 4.4.0 | Apache License 2.0 | Local Compose pin for appointment reservations, the notification platform, private messaging, the social activity feed, product search, and e-commerce checkout |
| OpenSearch container image | 3.10.1 | Apache License 2.0 | Local Compose pin for product search |
| OpenSearch Java client | 3.10.0 | Apache License 2.0 | Official `org.opensearch.client:opensearch-java` pin for product search |
| OpenSearch Testcontainers | 4.1.1 | Apache License 2.0 | Official `org.opensearch:opensearch-testcontainers` pin for product search integration tests |
| Silo container image | RELEASE.2026-12-16T00-00-00Z | GNU AGPLv3 | Local S3-compatible pin for video delivery. Official MinIO community images were not anonymously pullable on 2026-12-29 |
| AWS SDK for Java S3 | 2.61.7 | Apache License 2.0 | `software.amazon.awssdk:s3` and `url-connection-client` pin for video delivery |
| Testcontainers MinIO | 2.0.5 | MIT | `org.testcontainers:testcontainers-minio` used with the Silo image as a compatible substitute |

When a module adds a dependency or image, update this table with the exact version and license.

Original source-code licensing for this repository remains pending. See [LICENSE-PENDING.md](../LICENSE-PENDING.md).
