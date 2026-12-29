# Evidence — release candidate documentation

- Date: 2026-12-29
- Operator: local agent run
- Git revision: clean clone used `43c9190`. During this increment the owner committed `6a28c83` (`public portfolio release`) with most documentation. This agent did not commit or push. Remaining local files are listed in git status.
- Scope: public portfolio release candidate. Nothing was published, tagged, committed, or pushed.

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2, Compose v2.19.1
- Python: 3.11.4 for legacy labs
- Clean clone path: `/tmp/sdic-release-clone-2026-12-29`

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `git clone --local --no-hardlinks` of this repository into `/tmp/sdic-release-clone-2026-12-29` | 0 | PASS. Clone HEAD `43c9190` |
| `./mvnw -B verify` in the clean clone | 0 | PASS. Finished 2026-12-29T21:25:44Z |
| `bash labs/legacy/run-tests.sh` in the clean clone | 0 | PASS. 17 Java / 8 SQLite / 6 Python |
| URL shortener Compose demo on `127.0.0.1:8180`, first attempt | 1 | FAIL. Leftover shell `POSTGRES_USER=analytics` caused password authentication failure. See [release-2026-12-29/url-shortener-demo-app.log](release-2026-12-29/url-shortener-demo-app.log) |
| URL shortener Compose demo retry with explicit module credentials | 0 | PASS. Create 201, redirect 302, OpenAPI 200. Compose project `sdic-rc-url` removed |
| `./mvnw -f <module>/pom.xml -B verify -Pintegration` for all 18 registered modules in the clean clone | 0 | PASS. Matrix: [release-2026-12-29/clone-integration-matrix.tsv](release-2026-12-29/clone-integration-matrix.tsv) |
| Relative Markdown link check after documentation edits | 0 | PASS. 175 files, 931 links, 0 missing |
| `./mvnw -B verify` on the working tree after documentation edits | 0 | PASS. Finished 2026-12-29T21:42:25Z |
| Dedicated secret or dependency scanner |  | NOT RUN. Tools absent |
| External GitHub Actions |  | NOT RUN |
| Docker image builds |  | NOT RUN |
| Kubernetes deploy |  | NOT RUN |
| Measured benchmarks |  | NOT RUN |

Host port 5432 remained occupied by unrelated `reprise-postgres`. The demo used `POSTGRES_HOST_PORT=55432` and `REDIS_HOST_PORT=56379`. Unrelated containers `reprise-postgres`, `reprise-mailpit`, and `mariadb` were left running.

## Test summary

Clean-clone integration matrix, Failsafe totals:

| Module | Unit | Integration |
| --- | --- | --- |
| URL shortener | 27 | 7 |
| Rate limiter | 12 | 6 |
| Reservations | 10 | 7 |
| Notifications | 10 | 7 |
| Job scheduler | 11 | 7 |
| Private messaging | 9 | 8 |
| Social feed | 9 | 10 |
| Product search | 9 | 7 |
| Video delivery | 9 | 5 |
| Checkout | 10 | 9 |
| Payments | 10 | 8 |
| Ledger | 6 | 9 |
| Recruitment | 6 | 9 |
| Ride dispatch | 10 | 6 |
| Ingestion | 11 | 11 |
| Vector databases | 9 | 8 |
| RAG | 11 | 9 |
| MCP | 15 | 6 |

## Content scan

Sanitized summary: [release-2026-12-29/content-scan-summary.md](release-2026-12-29/content-scan-summary.md). This is not legal clearance.

## Status

- Overall: documentation candidate prepared. Public release **blocked**.
- Blockers: Amazon URL `UNRESOLVED`; scanners NOT RUN; external CI NOT RUN; image builds NOT RUN; Kubernetes deploy NOT RUN; benchmarks NOT RUN; case-study DB-down HTTP 500s. The owner later confirmed the Apache License 2.0 for original source code only.
- Local-only limitations: clone used `43c9190`, before the owner's `6a28c83` documentation commit. Demo and integration logs under `docs/evidence/release-2026-12-29/` are gitignored as `*.log`.
- Reproducible commands: clone locally, set `JAVA_HOME` to JDK 21, run `./mvnw -B verify`, `bash labs/legacy/run-tests.sh`, and one module demo with that module's own database user and password.
