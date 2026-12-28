# Evidence — URL shortener

- Date: 2026-12-28
- Operator: local agent run
- Git revision: working tree, not committed
- Scope: `case-studies/url-shortener`

## Environment

- OS: macOS
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2
- Images: `postgres:18.7`, `redis:8.10.5`
- Spring Boot: 4.2.1

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f case-studies/url-shortener/pom.xml -B verify` | 0 | PASS |
| `./mvnw -f case-studies/url-shortener/pom.xml -B verify -Pintegration` | 0 | PASS |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite 27 tests |
| Local Compose smoke on `127.0.0.1` | 0 | PASS |
| `./mvnw -f case-studies/url-shortener/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| k6 load script |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

The first smoke attempt used `curl -I`, which sends HEAD. The redirect matcher allowed only GET, so HEAD returned 401. The matcher was widened to `/r/**`, a HEAD assertion was added, and the smoke was repeated.

## Test summary

Unit and slice, Surefire:

- `DomainRulesTest`: 9
- `LinkServiceTest`: 12
- `LinkApiWebTest`: 6
- Total: 27, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `UrlShortenerIT`: 6
- `RedisOutageIT`: 1
- Total: 7, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 7

Categories covered by those runs: negative validation, concurrent alias create, collision retry, owner isolation, expiry, cache invalidation, Redis outage fallback, and database uniqueness.

## Coverage

Read from `target/site/jacoco/jacoco.csv` after the unit reactor verify. The same ratios were present after the earlier integration verify.

- Domain line coverage: 166 / 189 = 87.8%
- Domain branch coverage: 97 / 146
- Module line coverage: 583 / 686 = 85.0%
- The JaCoCo domain line check passed. No package was excluded to pass.

## Smoke

Compose published PostgreSQL on `127.0.0.1:5433` because host port 5432 was already in use, and Redis on `127.0.0.1:6379`.

- `GET /actuator/health` returned `UP`
- `POST /api/v1/links` returned 201 for alias `smoke2`
- First `GET /r/smoke2` returned 302, `X-Redirect-Source: database`
- Second `GET /r/smoke2` returned 302, `X-Redirect-Source: cache`
- `HEAD /r/smoke2` returned 302
- After `docker stop` of Redis, `GET /r/smoke2` returned 302, `X-Redirect-Source: database`
- Readiness stayed `UP` with Redis stopped
- OpenAPI listed `/api/v1/links`, `/api/v1/links/{code}`, and `/r/{code}`

No p95 or p99 was measured. The k6 script was not run.

Relative Markdown links after the index updates: 69 files, 284 links, 0 missing.

## Status

- Overall: PASS for local unit, integration, and smoke
- Blockers: none for those commands
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module.
- Reproducible commands: the two Maven commands above, then the README startup and curl examples
