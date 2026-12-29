# Verification matrix — 2026-12-29 repository audit

This matrix records the Prompt 21 local audit. It is not a production guarantee. External GitHub Actions remain **NOT RUN**. The audit is **not** "all complete": scanners, image builds, Kubernetes deploy, measured benchmarks, and several operational gates were not run or failed.

- Date: 2026-12-29
- Git revision: `e2efbe3` on `main`
- Java baseline: Homebrew OpenJDK 21.0.4
- Optional Java 25: Oracle 25.0.2
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- OS: macOS 26.6.2, Darwin 25.6.0, arm64
- Docker: Engine 24.0.2, Compose v2.19.1
- Python: 3.11.4 default; 3.12.6 present. Legacy script used 3.11.4
- Disk: 31 GiB free, 93% used
- Logs: [audit-2026-12-29/logs/](audit-2026-12-29/logs/)

Unit failsafe XML left from earlier `-Pintegration` runs is ignored. Unit logs did not invoke Failsafe. Integration counts come from this run's Failsafe reports.

## Registered modules

| Module | Unit command / count / status | Integration command / count / status | Smoke | Scan | Benchmark | Java | Timestamp | Blockers / next action |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `case-studies/url-shortener` | `./mvnw -f case-studies/url-shortener/pom.xml -B verify` / 27 / PASS | `./mvnw -f case-studies/url-shortener/pom.xml -B verify -Pintegration` / 7 / PASS | PASS on `127.0.0.1:8180`. Redis stop kept redirect 302. Concurrent alias 201/409. DB stop readiness 503, create **500** | gitleaks/trivy/osv **NOT RUN**. Heuristic secret grep 0 hits | **NOT RUN** | 21.0.4 unit+IT PASS; 25.0.2 unit PASS | unit 20:51:48Z; IT 20:52:13Z | Map DB outage to 503. Image build NOT RUN |
| `case-studies/distributed-rate-limiter` | unit verify / 12 / PASS | integration / 6 / PASS | PASS on `127.0.0.1:8181`. Redis stop: fail-closed 503, fail-open 200 | NOT RUN | NOT RUN | 21 PASS; 25 unit PASS | unit 20:52:22Z; IT 20:52:45Z | Image build NOT RUN |
| `case-studies/appointment-reservations` | unit verify / 10 / PASS | integration / 7 / PASS | PASS on `127.0.0.1:8182`. Concurrent hold 201/409. Foreign read 403. Kafka stop hold 201. DB stop slots **500** | NOT RUN | NOT RUN | 21 PASS; 25 unit PASS | unit 20:52:55Z; IT 20:53:22Z | Map DB outage to 503 |
| `case-studies/notification-platform` | unit verify / 10 / PASS | integration / 7 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 20:53:34Z; IT 20:54:08Z | Selected-demo smoke only |
| `case-studies/distributed-job-scheduler` | unit verify / 11 / PASS | integration / 7 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 20:54:25Z; IT 20:54:58Z | Domain line coverage 173/212 = 81.6% |
| `case-studies/private-messaging` | unit verify / 9 / PASS | integration / 8 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 20:55:14Z; IT 20:55:51Z | |
| `case-studies/social-activity-feed` | unit verify / 9 / PASS | integration / 10 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 20:56:07Z; IT 20:56:56Z | |
| `case-studies/product-search` | unit verify / 9 / PASS | integration / 7 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 20:57:09Z; IT 20:58:56Z | |
| `case-studies/video-delivery` | unit verify / 9 / PASS | integration / 5 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 20:59:11Z; IT 20:59:56Z | FFmpeg still NOT RUN |
| `case-studies/ecommerce-checkout` | unit verify / 10 / PASS | integration / 9 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 21:00:07Z; IT 21:00:57Z | |
| `case-studies/payment-orchestration` | unit verify / 10 / PASS | integration / 8 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 21:01:13Z; IT 21:01:53Z | Fake provider is the only provider |
| `case-studies/financial-ledger` | unit verify / 6 / PASS | integration / 9 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 21:02:13Z; IT 21:02:42Z | |
| `case-studies/multi-tenant-recruitment` | unit verify / 6 / PASS | integration / 9 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 21:02:53Z; IT 21:03:25Z | |
| `case-studies/ride-dispatch` | unit verify / 10 / PASS | integration / 6 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 21:03:36Z; IT 21:04:06Z | |
| `case-studies/event-ingestion-analytics` | unit verify / 11 / PASS | integration / 11 / PASS | PASS on `127.0.0.1:8195`. Duplicate 202. Tenant mismatch 403. South reader empty. Kafka stop accept 202, unpublished 1 then 0. DB stop accept **500** | NOT RUN | NOT RUN | 21 PASS; 25 unit PASS | unit 21:04:18Z; IT 21:04:51Z | Map DB outage to 503 |
| `artificial-intelligence/vector-databases` | unit verify / 9 / PASS | integration / 8 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 21:05:00Z; IT 21:05:24Z | Handler already maps DB errors to 503 |
| `artificial-intelligence/rag` | unit verify / 11 / PASS | integration / 9 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 21:05:35Z; IT 21:06:50Z | Real provider default off |
| `artificial-intelligence/mcp` | unit verify / 15 / PASS | integration / 6 / PASS | NOT RUN this audit | NOT RUN | n/a | 21 PASS; 25 unit PASS | unit 21:07:04Z; IT 21:07:44Z | Stdio identity is process env |

## Other gates

| Gate | Command | Status | Notes |
| --- | --- | --- | --- |
| Root unit reactor | `./mvnw -B verify` | PASS | Finished 2026-12-29T21:11:01Z |
| Root Java 25 | `./mvnw -B -Pjava25-compat verify` | PASS | Finished 2026-12-29T21:17:55Z. Compatibility only |
| Legacy labs | `bash labs/legacy/run-tests.sh` | PASS | 17 Java, 8 SQLite, 6 Python. Python 3.11.4. Finished during 21:08Z |
| Spring recipe | quarantined | NOT RUN | Do not start |
| JaCoCo domain lines | after this audit's `-Pintegration` | PASS | All 18 modules ≥ 80%. Lowest job scheduler 173/212 |
| OpenAPI live docs | selected smokes | PASS | URL and rate limiter `/v3/api-docs` listed versioned paths |
| README links | relative Markdown check | PASS | 163 files, 824 links, 0 missing after this matrix |
| CI YAML | inspection | present | External CI NOT RUN |
| Dependency scanner | gitleaks / trivy / osv-scanner | NOT RUN | Tools absent. No security pass claimed |
| Secret heuristic | local pattern grep | 0 hits | Not a scanner pass |
| Docker image builds | `docker build` per module | NOT RUN | |
| Kubernetes kustomize | `kustomize build kubernetes/url-shortener/overlays/local` | PASS | 13 documents |
| Kubernetes kubectl dry-run | `kubectl apply --dry-run=client` | FAIL | API `127.0.0.1:6443` refused. Cluster deploy NOT RUN |
| Benchmarks | `python3 benchmarks/run.py` | NOT RUN | Approval flag unset. Caps and allowlist checked |
| Official advisory pages | Spring Boot 4.2.1, Maven 3.10.3, springdoc 3.3.1, JaCoCo 0.8.16 | checked online | Boot 4.2.1 remains current on Maven Central metadata `lastUpdated` 20261217154109 |

## Domain coverage denominator

Counts are JaCoCo `LINE_COVERED / (LINE_MISSED + LINE_COVERED)` on `*.domain` after this audit's integration verify. No package was excluded to pass.

| Module | Covered | Missed | Ratio |
| --- | --- | --- | --- |
| URL shortener | 166 | 23 | 87.8% |
| Rate limiter | 80 | 11 | 87.9% |
| Reservations | 70 | 5 | 93.3% |
| Notifications | 149 | 14 | 91.4% |
| Job scheduler | 173 | 39 | 81.6% |
| Private messaging | 71 | 1 | 98.6% |
| Social feed | 103 | 5 | 95.4% |
| Product search | 133 | 1 | 99.3% |
| Video delivery | 83 | 12 | 87.4% |
| Checkout | 94 | 4 | 95.9% |
| Payments | 90 | 10 | 90.0% |
| Ledger | 83 | 9 | 90.2% |
| Recruitment | 122 | 12 | 91.0% |
| Ride dispatch | 96 | 5 | 95.0% |
| Ingestion | 96 | 12 | 88.9% |
| Vector databases | 137 | 2 | 98.6% |
| RAG | 129 | 14 | 90.2% |
| MCP | 84 | 5 | 94.4% |

JaCoCo branch coverage is lower and is not the repository gate. Job scheduler domain branches were 106 covered / 82 missed.

## Failure diagnosis

1. **DB outage returns HTTP 500** on URL shortener create, reservation slot list, and ingestion accept. Readiness correctly returned 503. Only vector-databases, RAG, and MCP map `DataAccessException` / `TransactionException` to 503. Case-study handlers generally omit that mapping. This is a material operational defect. No code change was made in this audit.
2. **Redis event-loop ERROR lines** appear in some integration logs during container shutdown (`rejectedExecution`). Builds still succeeded. Treat as shutdown noise unless a later run fails.
3. **URL shortener create response** used `PUBLIC_BASE_URL` default `http://127.0.0.1:8080` while the smoke listened on 8180. Set `PUBLIC_BASE_URL` when overriding `APP_PORT`.
4. **Homebrew JDK 21.0.4** is older than Temurin 21.0.13.1+2 listed on 2026-12-20. Runtime image pin is newer than the local JDK used for tests.
5. **Kubernetes client dry-run** could not run because Docker Desktop Kubernetes API refused connections. Do not treat kustomize success as a deploy.
6. **Unrelated containers** `reprise-postgres`, `reprise-mailpit`, and `mariadb` were left running. Audit Compose projects were removed.

## Missing modules and tests

Implemented and registered: 15 case studies plus vector databases, RAG, and MCP.

Not implemented: remaining planned case studies. `case-studies/README.md` does not name them. Theme folders remain indexes.

Not run in this audit:

- Compose smoke for 14 registered modules
- Live Kafka duplicate/reorder injection beyond ingestion HTTP duplicate and existing ITs
- Payment live smoke
- MCP/RAG/recruitment live tenant smoke
- Module Docker image builds
- Dedicated dependency and secret scanners
- Measured benchmarks
- Kubernetes deploy
- External CI
- Official MCP conformance suite

## Prioritized remediation

1. **P1.** After owner approval, map database and transaction failures to Problem Details 503 in case-study modules. Add a DB-down slice or IT assertion. Do not hide the current 500.
2. **P1.** Install and run a supported dependency scanner and secret scanner. Until then keep scan status NOT RUN.
3. **P2.** Build and inspect non-root module images; record digests.
4. **P2.** Re-run Kubernetes client dry-run when a local API is available. Deploy only with separate authorization to ephemeral kind/minikube.
5. **P2.** Smoke the remaining modules on unique loopback ports.
6. **P3.** Name remaining planned case studies in `case-studies/README.md`.
7. **P3.** Complete `docs/evidence/README.md` index rows for modules after e-commerce checkout.
8. **P3.** Upgrade the local JDK 21 patch before treating this machine as a fully patched 21 runtime.
9. **P3.** Run approved local benchmarks and fill measured tables only from those runs.
10. **P3.** Trigger external CI only when the owner asks to publish or open a remote run.

## Overall

Java 21 unit and integration verification for every registered module **PASS** on this machine. The repository audit as a whole is **not complete**. Required scanners, image builds, remaining smokes, measured benchmarks, Kubernetes deploy, and external CI are FAIL or NOT RUN. Do not report all gates green.
