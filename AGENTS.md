# Engineering contract

This file is the durable source of truth for humans and coding agents. Optional editor rules may point here; they do not replace this file.

Read this file and inspect the existing POM and README before any change.

## Working rules

- Scope one prompt per pull request.
- Do not run destructive git commands, discard unrelated edits, push, deploy, change remotes, or upload artifacts publicly.
- Do not commit or push unless the owner explicitly asks.
- Plan first, implement a small coherent increment, run checks, and show evidence.
- Preserve user changes and legacy code.
- Work locally. Do not publish, create remote repositories, access real customer data, or use paid APIs.
- If a prerequisite is missing, report it. Do not invent outputs, versions, test results, reviews, or metrics.

## Language, build, and design

- Java 21 is the baseline. Use the Maven Wrapper. Optional Java 25 checks are compatibility only.
- Use supported Spring Boot components from the root dependency management. Add no unneeded dependencies.
- Conventional packages live under `io.github.systemsdesignchallenger.<feature>`: `domain`, `application`, `adapters/in`, `adapters/out`, and `config` where applicable.
- Use dependency inversion, domain invariants, composition, and SOLID judiciously. Prefer records and immutability where they help.
- Avoid microservices or patterns for their own sake.
- Child POMs inherit the root through a relative path. Every application runs independently.
- Register a Maven child module only after `./mvnw -f <module>/pom.xml -B verify` succeeds. Do not list phantom modules.

## HTTP, security, and runtime

- REST APIs use versioning (`/api/v1`), validation, consistent Problem Details errors, correct status codes, a correlation ID, and an OpenAPI spec.
- Protect sensitive or private endpoints with Spring Security or an equivalent control.
- Bind default services to loopback. Synthetic development users must be explicit.
- Do not store plaintext real credentials. Auth bypass is limited to the test profile.
- Use environment-based credentials. Do not enable broad CORS or public debug endpoints.
- Enforce authorization at resource and tenant boundaries. Do not trust arbitrary client-supplied tenant headers.
- Apply data minimization, timeouts, bounded requests and concurrency, safe logs, and deterministic error behavior.
- No service is exposed publicly.

## Data and events

- For SQL, use Flyway versioned migrations, explicit constraints, indexes, transactional boundaries, and a concurrency strategy. Do not mutate schema implicitly through an ORM.
- For events, define schema and version, event ID, key, ordering, retries/backoff, and terminal failure handling.
- Assume at-least-once delivery across external boundaries. Do not claim exactly-once based solely on a broker.
- Use a transactional outbox or inbox where required. Deduplicate durably. Tie idempotency to the principal and request semantics.

## Module completeness

Every module includes:

- `README.md` and `README.pt-BR.md`
- real runnable source
- curl or equivalent sample calls
- `.env.example` where applicable
- a small per-app Docker Compose file restricted to localhost
- a non-root runtime Dockerfile if needed
- health and readiness endpoints
- metrics without PII or high cardinality
- Mermaid architecture and sequence diagrams
- an ADR on trade-offs
- an example failure drill
- chapter and lab mapping
- explicitly hypothetical capacity, SLO, and cost assumptions

No production guarantee. Keep API examples in sync with tests and code.

A case study lives only in its canonical folder under `case-studies/`. AI projects live only in `artificial-intelligence/vector-databases/`, `artificial-intelligence/rag/`, and `artificial-intelligence/mcp/`.

## Tests and evidence

- Use deterministic JUnit 5 and Mockito where useful.
- Do not mock the database or broker when proving integration.
- Default `./mvnw -f <module>/pom.xml -B verify` runs unit and appropriate slice tests through Surefire.
- Profile `-Pintegration` runs Failsafe `*IT` tests with Testcontainers and fails if required infrastructure is absent when requested.
- Do not set test skip flags or replace failed integrations with mocks.
- Include negative, concurrent, retry, and isolation tests.
- Avoid time sleeps. Use an injected `Clock`, latches or barriers, and bounded await.
- Enforce the JaCoCo target on the domain package, with rationale. The repository target is at least 80% line coverage on core deterministic business/domain code. Distinguish aggregate, module, and branch coverage. Do not exclude logic to pass.
- Document separate performance scripts. Do not present them as throughput claims.
- Use test-only fakes for payment, LLM, and tool systems where a real service is unnecessary. Distinguish fake contract tests from real provider or protocol validation.
- Record commands, runtime and dependency versions, date, exact test summaries, PASS/FAIL/NOT RUN, blockers, tests by category, local-only limitations, and reproducible commands in `docs/evidence/` or module docs.
- A test file existing is not a passed test. Never manufacture results or hide failures.
- Register a module in the active green CI build only when unit verification works. Track integration status separately until it has actually run.

## Content, licensing, and honesty

- Use only original or appropriately licensed code.
- Do not include employer source, production credentials, real payments, scraping, private data, or full copyrighted book content.
- Book content is not open source. Do not apply a code license to the book or cover.
- Use placeholders for unpublished Amazon links. Mark unresolved placeholders. Never fabricate reviews or statistics.
- Do not redistribute proprietary assets. Document third-party licenses.

## Finish each increment with

- a file tree or change summary
- commands executed and actual results
- limitations
- a suggested next pull request

## Current repository state

The bootstrap created the folder contract, root POM, Maven Wrapper, and documentation. Legacy labs L01–L14 live in `labs/legacy/` and have a local `run-tests.sh` result recorded in `docs/evidence/`. Theme folders and `docs/study-roadmap/` are study indexes, not application modules. The Spring recipe under `labs/legacy/examples/spring-recipe/` is quarantined and is not a registered module. The URL shortener in `case-studies/url-shortener/`, the distributed rate limiter in `case-studies/distributed-rate-limiter/`, the appointment reservations service in `case-studies/appointment-reservations/`, the notification platform in `case-studies/notification-platform/`, the distributed job scheduler in `case-studies/distributed-job-scheduler/`, private messaging in `case-studies/private-messaging/`, the social activity feed in `case-studies/social-activity-feed/`, product search in `case-studies/product-search/`, video delivery in `case-studies/video-delivery/`, e-commerce checkout in `case-studies/ecommerce-checkout/`, payment orchestration in `case-studies/payment-orchestration/`, the financial ledger in `case-studies/financial-ledger/`, multi-tenant recruitment in `case-studies/multi-tenant-recruitment/`, ride dispatch in `case-studies/ride-dispatch/`, event ingestion analytics in `case-studies/event-ingestion-analytics/`, vector databases in `artificial-intelligence/vector-databases/`, RAG in `artificial-intelligence/rag/`, and the MCP agent in `artificial-intelligence/mcp/` are registered application modules. Their local unit and integration results are recorded in `docs/evidence/`. The 2026-12-29 repository audit re-ran those modules and recorded the matrix in `docs/evidence/verification-matrix.md`. A 2026-12-29 release-candidate pass prepared portfolio documentation and re-verified a clean local clone. The owner confirmed the Apache License 2.0 for original source code only. Public release remains blocked on the remaining gates in `docs/release/checklist.md`. Other application modules are not implemented. External CI is **NOT RUN**. Local Java 25 unit compatibility for the registered modules passed on 2026-12-29 and is compatibility only.
