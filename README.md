# Systems Design Interview Challenger

Code companion to Anderson de Brito Oliveira's **Systems Design Interview Challenger**.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

## Book versus code

| Artifact | What it is | License / distribution |
| --- | --- | --- |
| Book, cover, and unpublished manuscript | Copyrighted instructional material | Not open source. Do not copy book chapters, figures, or cover art into this repository. |
| This repository | Original sample applications, labs, and engineering notes | Source-code license is pending owner confirmation. See [LICENSE-PENDING.md](LICENSE-PENDING.md). |

Amazon product URL: `UNRESOLVED` — placeholder until a published listing exists. Do not invent reviews, rankings, or sales figures.

The book explains interview reasoning. This repository holds runnable examples that illustrate those ideas. A passing local test is evidence for the code, not a production guarantee.

## Status

| Area | Status | Evidence |
| --- | --- | --- |
| Repository bootstrap, Maven Wrapper, root POM | Locally verified on 2026-12-28 | [docs/evidence/2026-12-28-bootstrap.md](docs/evidence/2026-12-28-bootstrap.md) |
| Topic folders | Study indexes | Theme READMEs point at labs and at the implemented case studies |
| URL shortener | Local unit and integration PASS on 2026-12-28 | [case-studies/url-shortener](case-studies/url-shortener/README.md), [docs/evidence/2026-12-28-url-shortener.md](docs/evidence/2026-12-28-url-shortener.md) |
| Distributed rate limiter | Local unit and integration PASS on 2026-12-28 | [case-studies/distributed-rate-limiter](case-studies/distributed-rate-limiter/README.md), [docs/evidence/2026-12-28-distributed-rate-limiter.md](docs/evidence/2026-12-28-distributed-rate-limiter.md) |
| Appointment reservations | Local unit and integration PASS on 2026-12-28 | [case-studies/appointment-reservations](case-studies/appointment-reservations/README.md), [docs/evidence/2026-12-28-appointment-reservations.md](docs/evidence/2026-12-28-appointment-reservations.md) |
| Notification platform | Local unit and integration PASS on 2026-12-28 | [case-studies/notification-platform](case-studies/notification-platform/README.md), [docs/evidence/2026-12-28-notification-platform.md](docs/evidence/2026-12-28-notification-platform.md) |
| Distributed job scheduler | Local unit and integration PASS on 2026-12-28 | [case-studies/distributed-job-scheduler](case-studies/distributed-job-scheduler/README.md), [docs/evidence/2026-12-28-distributed-job-scheduler.md](docs/evidence/2026-12-28-distributed-job-scheduler.md) |
| Private messaging | Local unit and integration PASS on 2026-12-28 | [case-studies/private-messaging](case-studies/private-messaging/README.md), [docs/evidence/2026-12-28-private-messaging.md](docs/evidence/2026-12-28-private-messaging.md) |
| Social activity feed | Local unit and integration PASS on 2026-12-28 | [case-studies/social-activity-feed](case-studies/social-activity-feed/README.md), [docs/evidence/2026-12-28-social-activity-feed.md](docs/evidence/2026-12-28-social-activity-feed.md) |
| Product search | Local unit and integration PASS on 2026-12-28 | [case-studies/product-search](case-studies/product-search/README.md), [docs/evidence/2026-12-28-product-search.md](docs/evidence/2026-12-28-product-search.md) |
| Video delivery | Local unit and integration PASS on 2026-12-29 | [case-studies/video-delivery](case-studies/video-delivery/README.md), [docs/evidence/2026-12-29-video-delivery.md](docs/evidence/2026-12-29-video-delivery.md) |
| E-commerce checkout | Local unit and integration PASS on 2026-12-29 | [case-studies/ecommerce-checkout](case-studies/ecommerce-checkout/README.md), [docs/evidence/2026-12-29-ecommerce-checkout.md](docs/evidence/2026-12-29-ecommerce-checkout.md) |
| Payment orchestration | Local unit and integration PASS on 2026-12-29 | [case-studies/payment-orchestration](case-studies/payment-orchestration/README.md), [docs/evidence/2026-12-29-payment-orchestration.md](docs/evidence/2026-12-29-payment-orchestration.md) |
| Financial ledger | Local unit and integration PASS on 2026-12-29 | [case-studies/financial-ledger](case-studies/financial-ledger/README.md), [docs/evidence/2026-12-29-financial-ledger.md](docs/evidence/2026-12-29-financial-ledger.md) |
| Multi-tenant recruitment | Local unit and integration PASS on 2026-12-29 | [case-studies/multi-tenant-recruitment](case-studies/multi-tenant-recruitment/README.md), [docs/evidence/2026-12-29-multi-tenant-recruitment.md](docs/evidence/2026-12-29-multi-tenant-recruitment.md) |
| Ride dispatch | Local unit and integration PASS on 2026-12-29 | [case-studies/ride-dispatch](case-studies/ride-dispatch/README.md), [docs/evidence/2026-12-29-ride-dispatch.md](docs/evidence/2026-12-29-ride-dispatch.md) |
| Event ingestion analytics | Local unit and integration PASS on 2026-12-29 | [case-studies/event-ingestion-analytics](case-studies/event-ingestion-analytics/README.md), [docs/evidence/2026-12-29-event-ingestion-analytics.md](docs/evidence/2026-12-29-event-ingestion-analytics.md) |
| Vector databases | Local unit and integration PASS on 2026-12-29 | [artificial-intelligence/vector-databases](artificial-intelligence/vector-databases/README.md), [docs/evidence/2026-12-29-vector-databases.md](docs/evidence/2026-12-29-vector-databases.md) |
| RAG | Local unit and integration PASS on 2026-12-29 | [artificial-intelligence/rag](artificial-intelligence/rag/README.md), [docs/evidence/2026-12-29-rag.md](docs/evidence/2026-12-29-rag.md) |
| MCP agent | Local unit and integration PASS on 2026-12-29 | [artificial-intelligence/mcp](artificial-intelligence/mcp/README.md), [docs/evidence/2026-12-29-mcp.md](docs/evidence/2026-12-29-mcp.md) |
| Legacy labs L01–L14 | Local script passed on 2026-12-28 | [docs/evidence/2026-12-28-legacy-labs.md](docs/evidence/2026-12-28-legacy-labs.md). Historical log is separate. External CI NOT RUN |
| Quarantined Spring recipe | NOT RUN | [labs/legacy/examples/spring-recipe/QUARANTINE.md](labs/legacy/examples/spring-recipe/QUARANTINE.md) |
| Unit tests for application modules | URL shortener PASS; rate limiter PASS; reservations PASS; notifications PASS; job scheduler PASS; private messaging PASS; social activity feed PASS; product search PASS; video delivery PASS; e-commerce checkout PASS; payment orchestration PASS; financial ledger PASS; multi-tenant recruitment PASS; ride dispatch PASS; event ingestion analytics PASS; vector databases PASS; RAG PASS; MCP agent PASS | Other application modules are not implemented |
| Integration tests (`-Pintegration`, Testcontainers) | URL shortener PASS, 7 tests; rate limiter PASS, 6 tests; reservations PASS, 7 tests; notifications PASS, 7 tests; job scheduler PASS, 7 tests; private messaging PASS, 8 tests; social activity feed PASS, 10 tests; product search PASS, 7 tests; video delivery PASS, 5 tests; e-commerce checkout PASS, 9 tests; payment orchestration PASS, 8 tests; financial ledger PASS, 9 tests; multi-tenant recruitment PASS, 9 tests; ride dispatch PASS, 6 tests; event ingestion analytics PASS, 11 tests; vector databases PASS, 8 tests; RAG PASS, 9 tests; MCP agent PASS, 6 tests | Other modules NOT RUN |
| Java 25 compatibility for modules | Local unit PASS on 2026-12-29 for all 18 registered modules; root `-Pjava25-compat verify` PASS | [docs/evidence/verification-matrix.md](docs/evidence/verification-matrix.md). Compatibility only. External CI NOT RUN |
| Repository audit | Local matrix recorded on 2026-12-29. Not all gates complete | [docs/evidence/verification-matrix.md](docs/evidence/verification-matrix.md), [docs/evidence/2026-12-29-repository-audit.md](docs/evidence/2026-12-29-repository-audit.md) |
| External GitHub Actions | NOT RUN | Workflows are present; this bootstrap did not publish or trigger remote CI |

A test file, workflow, or folder existing is not a passed test. Modules enter the active green CI build only after `./mvnw -f <module>/pom.xml -B verify` succeeds.

## Chapter mapping

The ranges below are the study correlation used by this companion. They are not a copy of chapter text. The week-by-week plan is [docs/study-roadmap/](docs/study-roadmap/).

| Topic folder | Chapter range | Code status |
| --- | --- | --- |
| [fundamentals/](fundamentals/) | 1–7 | Index only. Legacy L01 exists. Reservations and private messaging case studies are linked |
| [distributed-systems/](distributed-systems/) | 8–13 | Index only. Legacy L04, L05, L08 exist. Rate limiter, job scheduler, social feed, and ride dispatch case studies are linked |
| [design-patterns/](design-patterns/) | 56–62 | Index only |
| [java/](java/) | 26–30 | Index only. Legacy L07, L08 exist. Job scheduler, private messaging, social feed, product search, video delivery, e-commerce checkout, payment orchestration, financial ledger, multi-tenant recruitment, ride dispatch, event ingestion analytics, vector databases, RAG, and MCP concurrency tests are linked |
| [spring-boot/](spring-boot/) | 1–7, 31–36, 56–62 | Index only. Reservations, notification, job scheduler, private messaging, social feed, product search, video delivery, e-commerce checkout, payment orchestration, financial ledger, multi-tenant recruitment, ride dispatch, event ingestion analytics, vector databases, RAG, and MCP case studies are linked |
| [databases/](databases/) | 14–19 | Index only. Legacy L09–L11 exist as SQLite. Private messaging and social feed keyset reads are linked. Product search catalog constraints, video delivery metadata, checkout schemas, payment schemas, financial ledger constraints, multi-tenant recruitment tenant keys, ride dispatch assignment constraints, event ingestion analytics aggregate constraints, vector databases pgvector schema, RAG knowledge schema, and MCP ticket and approval schema are linked |
| [microservices/](microservices/) | 8–13, 31–36 | Index only |
| [kafka/](kafka/) | 20–25 | Index only. Legacy L09, L10, L12 exist as local models. Reservations, notifications, private messaging, the social feed, product search, e-commerce checkout, payment orchestration, multi-tenant recruitment, and event ingestion analytics use a Kafka outbox |
| [redis/](redis/) | 14–19 | Index only. Legacy L02, L03 exist in memory. Rate limiter uses Redis as the bucket store. Social feed uses Redis for the first page. Ride dispatch uses Redis GEO as a derived availability index |
| [opensearch/](opensearch/) | 14–19, 56–62 | Index only. Legacy L13 is in-process. Product search uses a real OpenSearch projection |
| [docker/](docker/) | 31–36 | Local Compose guide. Selected smokes recorded. Image builds NOT RUN |
| [kubernetes/](kubernetes/) | 31–36 | URL shortener manifests. Kustomize static check PASS. kubectl dry-run FAIL. Deploy NOT RUN |
| [artificial-intelligence/vector-databases/](artificial-intelligence/vector-databases/) | 59, 18, 33 | Implemented. Local fixture embeddings, pgvector cosine, ACL-before-rank, and hybrid RRF |
| [artificial-intelligence/rag/](artificial-intelligence/rag/) | 60, 59, 33 | Implemented. Grounded citations, abstention, ACL-filtered pgvector retrieval, and a deterministic extractive stub |
| [artificial-intelligence/mcp/](artificial-intelligence/mcp/) | 61, 33, 35 | Implemented. Fake planner, stdio MCP tools, and an independent approval gate |
| [case-studies/](case-studies/) | 37–51 | URL shortener, rate limiter, appointment reservations, notification platform, job scheduler, private messaging, social activity feed, product search, video delivery, e-commerce checkout, payment orchestration, financial ledger, multi-tenant recruitment, ride dispatch, and event ingestion analytics implemented; other cases planned |
| [labs/](labs/) | 1–62, by lab | Legacy L01–L14 implemented |
| [benchmarks/](benchmarks/) | — | Scripts present. Measured runs NOT RUN. No throughput claims |

See [docs/study-roadmap/](docs/study-roadmap/).

## Setup

Work locally. Do not expose services publicly.

### Required

- JDK 21. The default build enforces `[21,22)`.
- This repository's Maven Wrapper (`./mvnw`), which downloads Apache Maven 3.10.3.
- Git, if you are tracking local history. This bootstrap did not create a commit.

### Optional

- Docker Engine and Docker Compose, required later for Testcontainers and per-app Compose files.
- JDK 25, only for the optional compatibility profile `-Pjava25-compat`.
- Python 3.12, only for legacy labs.

### Platform notes

**macOS (Apple Silicon or Intel)**  
Install a JDK 21 distribution and point `JAVA_HOME` at it. Confirm `java -version` reports 21. On this bootstrap machine, Homebrew OpenJDK 21 was present at the path below, while `/usr/libexec/java_home -v 21` returned JDK 25 because 21 was not registered with the macOS Java wrapper.

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
java -version
./mvnw -version
```

Docker Desktop or another Docker Engine is enough for later integration work. Compose v2 is invoked as `docker compose`.

**Linux**  
Install Temurin or another TCK-tested JDK 21, Docker Engine, and the Compose plugin. Keep published ports on loopback.

**Windows**  
Use `mvnw.cmd`. The pinned Maven Wrapper 3.4.0 requires PowerShell for `mvnw.cmd`. Use JDK 21 and Docker Desktop with the WSL2 backend if that is your local engine.

### First commands

```bash
cp .env.example .env
./mvnw -B verify
```

The root project is a POM aggregator with dependency management. Registered child modules are the URL shortener, the distributed rate limiter, appointment reservations, the notification platform, the distributed job scheduler, private messaging, the social activity feed, product search, video delivery, e-commerce checkout, payment orchestration, the financial ledger, multi-tenant recruitment, ride dispatch, event ingestion analytics, vector databases, RAG, and the MCP agent. Each application builds independently:

```bash
./mvnw -f <module>/pom.xml -B verify
./mvnw -f <module>/pom.xml -B -Pintegration verify
```

There is no global Compose file that starts every app. When a module exists, its Compose file binds to localhost only.

Local scratch directories `.local-input/` and `.local-prompts/` are gitignored. Sample environment values live in [.env.example](.env.example).

## Toolchain

Pinned versions, dates, and source links are in [docs/adrs/0001-toolchain.md](docs/adrs/0001-toolchain.md).

- Java 21 baseline
- Spring Boot 4.2.1 dependency management
- JaCoCo line-coverage target of at least 80% on domain packages once modules exist
- Container tags pinned; `latest` is not used

## Engineering contract

Read [AGENTS.md](AGENTS.md) before changing the repository. It is the source of truth.

## Security and contribution

- [SECURITY.md](SECURITY.md)
- [CONTRIBUTING.md](CONTRIBUTING.md)
- [CHANGELOG.md](CHANGELOG.md)
- [docs/THIRD-PARTY.md](docs/THIRD-PARTY.md)

Do not commit secrets, real customer data, employer source, or copyrighted book content.
