# Labs

Legacy companion models live in [legacy/](legacy/). Chapter ranges follow the [study roadmap](../docs/study-roadmap/README.md). The URL shortener is implemented at [case-studies/url-shortener](../case-studies/url-shortener/README.md). The distributed rate limiter is implemented at [case-studies/distributed-rate-limiter](../case-studies/distributed-rate-limiter/README.md). Appointment reservations are implemented at [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.md). The notification platform is implemented at [case-studies/notification-platform](../case-studies/notification-platform/README.md). The distributed job scheduler is implemented at [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.md). Private messaging is implemented at [case-studies/private-messaging](../case-studies/private-messaging/README.md). The social activity feed is implemented at [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.md). Product search is implemented at [case-studies/product-search](../case-studies/product-search/README.md). Video delivery is implemented at [case-studies/video-delivery](../case-studies/video-delivery/README.md). E-commerce checkout is implemented at [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.md). Payment orchestration is implemented at [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.md). The financial ledger is implemented at [case-studies/financial-ledger](../case-studies/financial-ledger/README.md). Multi-tenant recruitment is implemented at [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md). Ride dispatch is implemented at [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md). Event ingestion analytics is implemented at [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.md). L01, L02, L03, L04, L05, L06, L07, L08, L09, L10, L11, and L12 remain educational models and do not prove those services.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

## Run the executed labs

Requirements: JDK 21 (the `java` launcher must include the compiler and `jdk.httpserver`), Python 3.12 or newer with the standard-library `sqlite3` module, and Bash. The script calls `python3` and `java`. No third-party packages are installed.

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
shim="$(mktemp -d)"
ln -s "$(command -v python3.12)" "$shim/python3"
export PATH="$JAVA_HOME/bin:$shim:$PATH"
java -version
python3 --version
python3 -c 'import sqlite3; print("SQLite", sqlite3.sqlite_version)'
bash labs/legacy/run-tests.sh
rm -rf "$shim"
```

On GitHub Actions, `actions/setup-java` and `actions/setup-python` put Java 21 and Python 3.12 on `PATH`, so the workflow runs `bash run-tests.sh` with working directory `labs/legacy`.

The historical log is [legacy/test-results.txt](legacy/test-results.txt). It is not a current CI result. The first recorded local run is [../docs/evidence/2026-12-28-legacy-labs.md](../docs/evidence/2026-12-28-legacy-labs.md). The 2026-12-29 audit re-ran the script and recorded PASS in [../docs/evidence/2026-12-29-repository-audit.md](../docs/evidence/2026-12-29-repository-audit.md).

## Local-model limits

These tests check in-process or local-SQLite behavior. They do not measure production throughput, distributed consensus, a real payment network, embedding quality, approximate nearest neighbor search, or MCP interoperability. No external service is contacted.

## Catalog

| Lab | What the local model checks | Source | Book chapter | Canonical project | Status |
| --- | --- | --- | --- | --- | --- |
| L01 | One booking winner, caller-scoped replay, loopback HTTP conflict | `legacy/Labs.java` | 1–7 | `spring-boot/` booking service | Planned. Legacy model implemented |
| L02 | Versioned cache rejects stale fills | `legacy/Labs.java` | 14–19 | `redis/` | Planned. Legacy model implemented |
| L03 | In-memory token bucket with an injected clock | `legacy/Labs.java` | 1–7, 14–19 | `redis/` | Planned. Legacy model implemented. The quarantined Redis script is a fixed window, not this bucket |
| L04 | Allocated regional quota | `legacy/Labs.java` | 8–13 | [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md) | Recruitment module stores a per-tenant quota. Legacy model remains educational |
| L05 | Fenced lease rejects an expired owner | `legacy/Labs.java` | 8–13 | [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md) | Dispatch module fences offers with a generation token. Legacy model remains educational |
| L06 | Ambiguous payment result against a fake provider | `legacy/Labs.java` | 8–13, 37–51 | [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.md) | Payment module implemented. Checkout also uses the same educational ambiguity. Legacy fake remains educational |
| L07 | Atomic in-memory transfer and overflow | `legacy/Labs.java` | 26–30 | [case-studies/financial-ledger](../case-studies/financial-ledger/README.md) | Ledger module implemented. Legacy in-memory model remains educational |
| L08 | Bulkhead saturation and release | `legacy/Labs.java` | 8–13 | [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md) | Dispatch module bounds nearby search. Legacy model remains educational |
| L09 | Reservation plus transactional outbox on SQLite | `legacy/sql_labs.py` | 14–19, 20–25 | [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md) | Recruitment module uses a PostgreSQL outbox. SQLite model remains educational |
| L10 | Consumer dedup and crash-before-commit | `legacy/sql_labs.py` | 20–25 | [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.md) | Analytics module deduplicates the Kafka inbox. SQLite model remains educational |
| L11 | Keyset pagination with equal timestamps | `legacy/sql_labs.py` | 14–19 | [case-studies/financial-ledger](../case-studies/financial-ledger/README.md) | Ledger and recruitment modules use PostgreSQL keyset reads. SQLite model remains educational |
| L12 | Event-time windows, duplicates, and lateness | `legacy/Labs.java` | 20–25 | [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.md) | Analytics module applies UTC tumbling windows and allowed lateness. Legacy model remains educational |
| L13 | Exact cosine order plus tenant and deletion filters | `legacy/ai_labs.py` | 56–62 | [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.md) and [artificial-intelligence/rag](../artificial-intelligence/rag/README.md) | Vector databases and RAG modules implemented. L13 remains an educational in-process model |
| L14 | Approval gate for amount, expiry, tenant, and replay | `legacy/ai_labs.py` | 31–36, 56–62 | [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.md) | MCP module implemented. L14 remains an educational in-process model |

## Quarantine

[legacy/examples/spring-recipe/](legacy/examples/spring-recipe/) is an unexecuted Spring Boot 3.5 sketch. It is not registered in the root POM. Its demo password is not imported into deployment configuration. Do not start its Compose file, image, or Kubernetes manifest.

The original GitHub workflow is kept at [legacy/examples/original-workflow/test.yml](legacy/examples/original-workflow/test.yml). The active workflow is [.github/workflows/legacy-labs.yml](../.github/workflows/legacy-labs.yml).
