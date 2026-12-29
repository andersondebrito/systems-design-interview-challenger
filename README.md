# Systems Design Interview Challenger

Code companion to Anderson de Brito Oliveira's **Systems Design Interview Challenger**.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This repository is a local study portfolio of runnable systems. It is not a production deployment and not a copy of the book. Original source code is licensed under the Apache License 2.0. Public release still waits on visibility and the remaining gates.

## Problem

Interview answers often stop at a diagram. This companion keeps the same design questions attached to original sample services that can be built, tested, and broken on a laptop. Each implemented module records what it stores, what it refuses, and which failure was actually exercised.

## Book versus code

| Artifact | What it is | License / distribution |
| --- | --- | --- |
| Book, cover, and unpublished manuscript | Copyrighted instructional material | Not open source. Do not copy book chapters, figures, questionnaires, answer keys, Kindle files, or cover art into this repository. |
| This repository | Original sample applications, labs, and engineering notes | Apache License 2.0, source code only. See [LICENSE](LICENSE) and [docs/license-decision.md](docs/license-decision.md). |

Amazon product URL: `UNRESOLVED` — placeholder until the owner supplies a published listing. Do not invent buy links, ISBNs, reviews, rankings, user counts, endorsements, or badges.

Cover art is omitted. Display a cover only if the owner supplies approved art and permission for public use.

KDP Select exclusivity, where it applies to the book, is unchanged by this code companion. A source-code license would not apply to book artwork or text.

## Status words

| Word | Meaning |
| --- | --- |
| planned | Folder or module is not implemented |
| unit-tested | `./mvnw -f <module>/pom.xml -B verify` passed locally |
| integration-tested | `./mvnw -f <module>/pom.xml -B verify -Pintegration` passed locally with Testcontainers |
| blocked | A required release or operational gate failed or was not run |

A test file, workflow, or folder existing is not a passed test. External GitHub Actions remain **NOT RUN**.

## Implemented modules

Local unit and integration results below were re-run on 2026-12-29. Details: [docs/evidence/verification-matrix.md](docs/evidence/verification-matrix.md).

| Module | Path | Status | Evidence |
| --- | --- | --- | --- |
| URL shortener | [case-studies/url-shortener](case-studies/url-shortener/README.md) | integration-tested, 27 unit / 7 IT | [verification matrix](docs/evidence/verification-matrix.md) |
| Distributed rate limiter | [case-studies/distributed-rate-limiter](case-studies/distributed-rate-limiter/README.md) | integration-tested, 12 / 6 | [verification matrix](docs/evidence/verification-matrix.md) |
| Appointment reservations | [case-studies/appointment-reservations](case-studies/appointment-reservations/README.md) | integration-tested, 10 / 7 | [verification matrix](docs/evidence/verification-matrix.md) |
| Notification platform | [case-studies/notification-platform](case-studies/notification-platform/README.md) | integration-tested, 10 / 7 | [verification matrix](docs/evidence/verification-matrix.md) |
| Distributed job scheduler | [case-studies/distributed-job-scheduler](case-studies/distributed-job-scheduler/README.md) | integration-tested, 11 / 7 | [verification matrix](docs/evidence/verification-matrix.md) |
| Private messaging | [case-studies/private-messaging](case-studies/private-messaging/README.md) | integration-tested, 9 / 8 | [verification matrix](docs/evidence/verification-matrix.md) |
| Social activity feed | [case-studies/social-activity-feed](case-studies/social-activity-feed/README.md) | integration-tested, 9 / 10 | [verification matrix](docs/evidence/verification-matrix.md) |
| Product search | [case-studies/product-search](case-studies/product-search/README.md) | integration-tested, 9 / 7 | [verification matrix](docs/evidence/verification-matrix.md) |
| Video delivery | [case-studies/video-delivery](case-studies/video-delivery/README.md) | integration-tested, 9 / 5 | [verification matrix](docs/evidence/verification-matrix.md) |
| E-commerce checkout | [case-studies/ecommerce-checkout](case-studies/ecommerce-checkout/README.md) | integration-tested, 10 / 9 | [verification matrix](docs/evidence/verification-matrix.md) |
| Payment orchestration | [case-studies/payment-orchestration](case-studies/payment-orchestration/README.md) | integration-tested, 10 / 8 | [verification matrix](docs/evidence/verification-matrix.md) |
| Financial ledger | [case-studies/financial-ledger](case-studies/financial-ledger/README.md) | integration-tested, 6 / 9 | [verification matrix](docs/evidence/verification-matrix.md) |
| Multi-tenant recruitment | [case-studies/multi-tenant-recruitment](case-studies/multi-tenant-recruitment/README.md) | integration-tested, 6 / 9 | [verification matrix](docs/evidence/verification-matrix.md) |
| Ride dispatch | [case-studies/ride-dispatch](case-studies/ride-dispatch/README.md) | integration-tested, 10 / 6 | [verification matrix](docs/evidence/verification-matrix.md) |
| Event ingestion analytics | [case-studies/event-ingestion-analytics](case-studies/event-ingestion-analytics/README.md) | integration-tested, 11 / 11 | [verification matrix](docs/evidence/verification-matrix.md) |
| Vector databases | [artificial-intelligence/vector-databases](artificial-intelligence/vector-databases/README.md) | integration-tested, 9 / 8 | [verification matrix](docs/evidence/verification-matrix.md) |
| RAG | [artificial-intelligence/rag](artificial-intelligence/rag/README.md) | integration-tested, 11 / 9 | [verification matrix](docs/evidence/verification-matrix.md) |
| MCP agent | [artificial-intelligence/mcp](artificial-intelligence/mcp/README.md) | integration-tested, 15 / 6 | [verification matrix](docs/evidence/verification-matrix.md) |
| Legacy labs L01–L14 | [labs/legacy](labs/legacy/README.md) | local script PASS, 17 Java / 8 SQLite / 6 Python | [2026-12-29 audit](docs/evidence/2026-12-29-repository-audit.md) |
| Remaining case studies | planned: no directory yet | planned | [case-studies/README.md](case-studies/README.md) |
| Quarantined Spring recipe | [labs/legacy/examples/spring-recipe](labs/legacy/examples/spring-recipe/QUARANTINE.md) | blocked / NOT RUN | Do not start |
| Source-code license | [LICENSE](LICENSE) | Apache License 2.0, source code only | Book and cover stay outside this license |
| External CI | `.github/workflows/` | blocked / NOT RUN | Workflows exist; remote CI has not run |
| Dependency and secret scanners | — | blocked / NOT RUN | Tools were absent |
| Docker image builds | module Dockerfiles | blocked / NOT RUN | |
| Kubernetes deploy | [kubernetes/](kubernetes/README.md) | blocked | Kustomize PASS; kubectl dry-run FAIL; deploy NOT RUN |
| Measured benchmarks | [benchmarks/](benchmarks/README.md) | blocked / NOT RUN | Scripts exist; no approved measurement run |

Portfolio summaries: [docs/portfolio/](docs/portfolio/README.md).

## Chapter and lab mapping

Chapter ranges are a study correlation. They are not a copy of chapter text. The week-by-week plan is [docs/study-roadmap/](docs/study-roadmap/).

| Topic folder | Chapter range | Code status |
| --- | --- | --- |
| [fundamentals/](fundamentals/) | 1–7 | Index only. Legacy L01 exists. Reservations and private messaging are linked |
| [distributed-systems/](distributed-systems/) | 8–13 | Index only. Legacy L04, L05, L08 exist. Rate limiter, job scheduler, social feed, and ride dispatch are linked |
| [design-patterns/](design-patterns/) | 56–62 | Index only |
| [java/](java/) | 26–30 | Index only. Legacy L07, L08 exist. Concurrency tests from the implemented modules are linked |
| [spring-boot/](spring-boot/) | 1–7, 31–36, 56–62 | Index only. Implemented Spring Boot modules are linked |
| [databases/](databases/) | 14–19 | Index only. Legacy L09–L11 exist as SQLite. Implemented schemas are linked |
| [microservices/](microservices/) | 8–13, 31–36 | Index only |
| [kafka/](kafka/) | 20–25 | Index only. Legacy L09, L10, L12 exist as local models. Outbox modules are linked |
| [redis/](redis/) | 14–19 | Index only. Rate limiter, social feed, and ride dispatch use Redis |
| [opensearch/](opensearch/) | 14–19, 56–62 | Index only. Product search uses a real OpenSearch projection |
| [docker/](docker/) | 31–36 | Local Compose guide. Image builds NOT RUN |
| [kubernetes/](kubernetes/) | 31–36 | URL shortener manifests. Deploy NOT RUN |
| [artificial-intelligence/vector-databases/](artificial-intelligence/vector-databases/) | 59, 18, 33 | integration-tested |
| [artificial-intelligence/rag/](artificial-intelligence/rag/) | 60, 59, 33 | integration-tested |
| [artificial-intelligence/mcp/](artificial-intelligence/mcp/) | 61, 33, 35 | integration-tested |
| [case-studies/](case-studies/) | 37–51 | 15 case studies integration-tested; other cases planned |
| [labs/](labs/) | 1–62, by lab | Legacy L01–L14 implemented |
| [benchmarks/](benchmarks/) | — | Scripts present. Measured runs NOT RUN |

## Quick start

Work locally. Do not expose services publicly.

### Required

- JDK 21. The default build enforces `[21,22)`.
- This repository's Maven Wrapper (`./mvnw`), which downloads Apache Maven 3.10.3.
- Git, if you are tracking local history.

### Optional

- Docker Engine and Docker Compose, required for Testcontainers and per-app Compose files.
- JDK 25, only for `-Pjava25-compat`. Local Java 25 unit checks passed on 2026-12-29 and are compatibility only.
- Python 3.12, for legacy labs. The 2026-12-29 lab re-run used Python 3.11.4 successfully.

### Platform notes

**macOS**

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
java -version
./mvnw -version
```

On the verification machine, `/usr/libexec/java_home -v 21` was not a reliable JDK 21 selector. Point `JAVA_HOME` at a real JDK 21 install.

**Linux**  
Install Temurin or another TCK-tested JDK 21, Docker Engine, and the Compose plugin. Keep published ports on loopback.

**Windows**  
Use `mvnw.cmd`. The pinned Maven Wrapper 3.4.0 requires PowerShell for `mvnw.cmd`.

### First commands

```bash
cp .env.example .env
./mvnw -B verify
```

Then run one demo, for example the URL shortener, using its README. There is no global Compose file that starts every app.

```bash
./mvnw -f case-studies/url-shortener/pom.xml -B verify
./mvnw -f case-studies/url-shortener/pom.xml -B -Pintegration verify
bash labs/legacy/run-tests.sh
```

Local scratch directories `.local-input/` and `.local-prompts/` are gitignored. Sample environment values live in [.env.example](.env.example).

Clean-clone notes from this release candidate are in [docs/evidence/2026-12-29-release-candidate.md](docs/evidence/2026-12-29-release-candidate.md).

## Toolchain

Pinned versions, dates, and source links are in [docs/adrs/0001-toolchain.md](docs/adrs/0001-toolchain.md).

- Java 21 baseline
- Spring Boot 4.2.1 dependency management
- JaCoCo line-coverage target of at least 80% on domain packages
- Container tags pinned; `latest` is not used

## Engineering contract

Read [AGENTS.md](AGENTS.md) before changing the repository.

## Security, contribution, and release

- [SECURITY.md](SECURITY.md)
- [CONTRIBUTING.md](CONTRIBUTING.md)
- [CHANGELOG.md](CHANGELOG.md)
- [LICENSE](LICENSE)
- [docs/THIRD-PARTY.md](docs/THIRD-PARTY.md)
- [docs/evidence/](docs/evidence/README.md)
- [docs/release/checklist.md](docs/release/checklist.md)
- [docs/release/pr-description.md](docs/release/pr-description.md)

Do not commit secrets, real customer data, employer source, or copyrighted book content. Do not tag or publish a release until the owner completes the checklist.
