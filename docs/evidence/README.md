# Test evidence

Record actual runs here or in module docs. A test file existing is not a passed test. Status words are defined in [STATUS.md](STATUS.md).

Copy the template below. Fill every field from a real command. Use `PASS`, `FAIL`, or `NOT RUN`. If a command was not executed, write `NOT RUN` and the blocker.

## Template

```markdown
# Evidence — <module or task>

- Date:
- Operator:
- Git revision: <none / hash>
- Scope: <root / module path>

## Environment

- OS:
- Java:
- Maven / Wrapper:
- Docker:
- Other:

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `...` |  | PASS / FAIL / NOT RUN |

## Test summary

- Unit / slice:
- Integration:
- Negative:
- Concurrent:
- Retry:
- Isolation:

Exact Surefire/Failsafe totals:

## Coverage

- Domain line coverage:
- Module line coverage:
- Aggregate coverage:
- Branch coverage:
- Notes: do not exclude logic to pass

## Status

- Overall: PASS / FAIL / NOT RUN
- Blockers:
- Local-only limitations:
- Reproducible commands:
```

## Recorded evidence

| Date | Scope | Status | File |
| --- | --- | --- | --- |
| 2026-12-28 | Repository bootstrap | Root Maven PASS; application tests NOT RUN; external CI NOT RUN | [2026-12-28-bootstrap.md](2026-12-28-bootstrap.md) |
| 2026-12-28 | Legacy labs L01–L14 | Local script PASS, 17 Java / 8 SQLite / 6 Python; Spring recipe NOT RUN; external CI NOT RUN | [2026-12-28-legacy-labs.md](2026-12-28-legacy-labs.md) |
| 2026-12-28 | Study roadmap and theme indexes | Documentation only. No new tests. Link checks recorded in the evidence file | [2026-12-28-study-roadmap.md](2026-12-28-study-roadmap.md) |
| 2026-12-28 | URL shortener | Unit PASS 27; integration PASS 7; external CI NOT RUN; Java 25 NOT RUN | [2026-12-28-url-shortener.md](2026-12-28-url-shortener.md) |
| 2026-12-28 | Distributed rate limiter | Unit PASS 12; integration PASS 6; external CI NOT RUN; Java 25 NOT RUN | [2026-12-28-distributed-rate-limiter.md](2026-12-28-distributed-rate-limiter.md) |
| 2026-12-28 | Appointment reservations | Unit PASS 10; integration PASS 7; external CI NOT RUN; Java 25 NOT RUN | [2026-12-28-appointment-reservations.md](2026-12-28-appointment-reservations.md) |
| 2026-12-28 | Notification platform | Unit PASS 10; integration PASS 7; external CI NOT RUN; Java 25 NOT RUN | [2026-12-28-notification-platform.md](2026-12-28-notification-platform.md) |
| 2026-12-28 | Distributed job scheduler | Unit PASS 11; integration PASS 7; external CI NOT RUN; Java 25 NOT RUN | [2026-12-28-distributed-job-scheduler.md](2026-12-28-distributed-job-scheduler.md) |
| 2026-12-28 | Private messaging | Unit PASS 9; integration PASS 8; external CI NOT RUN; Java 25 NOT RUN | [2026-12-28-private-messaging.md](2026-12-28-private-messaging.md) |
| 2026-12-28 | Social activity feed | Unit PASS 9; integration PASS 10; external CI NOT RUN; Java 25 NOT RUN | [2026-12-28-social-activity-feed.md](2026-12-28-social-activity-feed.md) |
| 2026-12-28 | Product search | Unit PASS 9; integration PASS 7; external CI NOT RUN; Java 25 NOT RUN | [2026-12-28-product-search.md](2026-12-28-product-search.md) |
| 2026-12-28 | GitHub Actions artifact names | Local sanitizer PASS; actionlint PASS; external CI NOT RUN | [2026-12-28-ci-artifact-names.md](2026-12-28-ci-artifact-names.md) |
| 2026-12-29 | Video delivery | Unit PASS 9; integration PASS 5; external CI NOT RUN; Java 25 NOT RUN; FFmpeg NOT RUN | [2026-12-29-video-delivery.md](2026-12-29-video-delivery.md) |
| 2026-12-29 | E-commerce checkout | Unit PASS 10; integration PASS 9 after the concurrent retry fix; external CI NOT RUN | [2026-12-29-ecommerce-checkout.md](2026-12-29-ecommerce-checkout.md) |
| 2026-12-29 | Payment orchestration | Unit PASS 10; integration PASS 8; external CI NOT RUN | [2026-12-29-payment-orchestration.md](2026-12-29-payment-orchestration.md) |
| 2026-12-29 | Financial ledger | Unit PASS 6; integration PASS 9; external CI NOT RUN | [2026-12-29-financial-ledger.md](2026-12-29-financial-ledger.md) |
| 2026-12-29 | Multi-tenant recruitment | Unit PASS 6; integration PASS 9; external CI NOT RUN | [2026-12-29-multi-tenant-recruitment.md](2026-12-29-multi-tenant-recruitment.md) |
| 2026-12-29 | Ride dispatch | Unit PASS 10; integration PASS 6; external CI NOT RUN | [2026-12-29-ride-dispatch.md](2026-12-29-ride-dispatch.md) |
| 2026-12-29 | Event ingestion analytics | Unit PASS 11; integration PASS 11; external CI NOT RUN | [2026-12-29-event-ingestion-analytics.md](2026-12-29-event-ingestion-analytics.md) |
| 2026-12-29 | Vector databases | Unit PASS 9; integration PASS 8; external CI NOT RUN | [2026-12-29-vector-databases.md](2026-12-29-vector-databases.md) |
| 2026-12-29 | RAG | Unit PASS 11; integration PASS 9; external CI NOT RUN | [2026-12-29-rag.md](2026-12-29-rag.md) |
| 2026-12-29 | MCP agent | Unit PASS 15; integration PASS 6; external CI NOT RUN | [2026-12-29-mcp.md](2026-12-29-mcp.md) |
| 2026-12-29 | Repository audit | Unit and integration PASS for 18 modules; scanners, image builds, benchmarks, k8s deploy, external CI NOT RUN or FAIL | [verification-matrix.md](verification-matrix.md), [2026-12-29-repository-audit.md](2026-12-29-repository-audit.md) |
| 2026-12-29 | Release candidate documentation | Clean clone unit, labs, demo, and 18-module integration PASS. Public release remains blocked | [2026-12-29-release-candidate.md](2026-12-29-release-candidate.md) |
