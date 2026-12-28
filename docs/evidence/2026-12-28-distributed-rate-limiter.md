# Evidence — Distributed rate limiter

- Date: 2026-12-28
- Operator: local agent run
- Git revision: working tree, not committed
- Scope: `case-studies/distributed-rate-limiter`

## Environment

- OS: macOS
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2
- Images: `redis:8.10.5`
- Spring Boot: 4.2.1

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B verify` | 0 | PASS, 12 tests |
| `./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B verify -Pintegration` first run | 1 | FAIL, `RedisOutageIT` recovery returned 503 after container restart remapped the host port |
| `./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B verify -Pintegration` after pause/unpause fix | 0 | PASS, 6 tests |
| Local Compose smoke on `127.0.0.1:8081` first run | 0 | FAIL for Retry-After units: denial returned `retryAfterSeconds: 406` |
| `./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B verify` after Lua retry fix | 0 | PASS, 12 tests |
| `./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B verify -Pintegration` after Lua retry fix | 0 | PASS, 6 tests |
| Local Compose smoke after Lua retry fix | 0 | PASS |
| `scripts/demo-two-clients.sh` | 0 | PASS |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite 27 + 12 tests |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

The first integration run stopped and started Redis. The mapped port changed and Lettuce kept the old address, so recovery stayed 503. The test now pauses and unpauses the container and waits up to 5 seconds for recovery.

The first smoke showed that Lua computed retry as milliseconds while the API labeled the value as seconds. The script now uses `math.ceil(missing / refill)`. The integration denial asserts `Retry-After: 1`.

## Test summary

Unit and slice, Surefire, after the Lua fix:

- `AdmissionApiWebTest`: 4
- `AdmissionServiceTest`: 2
- `TokenBucketMathTest`: 6
- Total: 12, failures 0, errors 0, skipped 0

Integration, Failsafe, after the Lua fix:

- `RedisOutageIT`: 1
- `RateLimiterIT`: 5
- Total: 6, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 6

Categories covered by those runs: first request, refill, time regression, zero and boundary costs, retry time, independent keys, concurrent no-refill burst, sample-filter enforcement, Redis outage, fail-open, and recovery.

`RateLimiterIT.concurrentBurstCannotExceedCapacity` sent 16 concurrent `burst` admissions with capacity 8 and refill 0. The passing run recorded 8 allows and 8 denials.

`RateLimiterIT.twoClientDemoLeavesTheSecondClientIndependent` recorded 5 allows and 1 denial for `client-a`, then 200 for `client-b`.

## Coverage

Read from `target/site/jacoco/jacoco.csv` after the root reactor unit verify.

- Domain line coverage: 80 / 91 = 87.9%
- Domain branch coverage: 41 / 62 = 66.1%
- Module line coverage: 259 / 287 = 90.2%
- Module branch coverage: 84 / 129 = 65.1%
- The JaCoCo domain line check passed. No package was excluded to pass.

## Smoke

Compose published Redis on `127.0.0.1:6379`. The app bound to `127.0.0.1:8081`.

- `GET /actuator/health` returned `UP`
- Five `POST /api/v1/admissions` for `client-a` / `demo` returned 200 with remaining 4, 3, 2, 1, 0
- Sixth admission returned 429, `RateLimit-Remaining: 0`, `Retry-After: 1`, `retryAfterSeconds: 1`
- `client-b` on `demo` returned 200, remaining 4
- `GET /api/v1/sample` returned 200, `RateLimit-Policy: sample`, remaining 2
- After `docker pause` of Redis, demo admission returned 503
- `/api/v1/low-risk` returned 200 with `X-RateLimit-Fallback: fail-open`
- After unpause, a demo admission returned 200
- OpenAPI listed `/api/v1/admissions`, `/api/v1/sample`, and `/api/v1/low-risk`
- Prometheus exposed `rate_limiter_decisions_total` with labels `policy` and `decision` only

`scripts/demo-two-clients.sh` then recorded `client-a` 200, 200, 200, 200, 200, 429 with `retryAfterSeconds: 1`, and `client-b` 200 with remaining 4.

No p95 or p99 was measured. No load script claimed throughput.

Relative Markdown links after the index updates: 77 files, 315 links, 0 missing.

## Status

- Overall: PASS for local unit, integration, smoke, and two-client demo
- Blockers: none for those commands
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. Redis failover and geo-distribution were not deployed.
- Reproducible commands: the two Maven commands above, then the README startup and curl examples
