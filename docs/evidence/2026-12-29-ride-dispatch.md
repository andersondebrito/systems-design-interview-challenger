# Evidence — Ride dispatch

- Date: 2026-12-29
- Operator: local agent run
- Git revision: working tree on `8befea9`, not committed
- Scope: `case-studies/ride-dispatch`

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2
- Images: `postgres:18.7`, `redis:8.10.5`
- Spring Boot: 4.2.1

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f case-studies/ride-dispatch/pom.xml -B verify` | 0 | PASS, 10 tests. Finished 2026-12-29T18:08:44Z |
| `./mvnw -f case-studies/ride-dispatch/pom.xml -B verify -Pintegration` first run | 1 | FAIL, Failsafe 6 tests, 1 failure. Finished 2026-12-29T18:09:20Z |
| `./mvnw -f case-studies/ride-dispatch/pom.xml -B verify -Pintegration` after radius-test fixture fix | 0 | PASS, Surefire 10, Failsafe 6. Finished 2026-12-29T18:10:02Z |
| Local Compose smoke on `127.0.0.1:8094` | 0 | PASS |
| Redis stop drill | 0 | PASS |
| `scripts/load-dispatch.sh` | 0 | `measured_local_elapsed_seconds=2.338` |
| `./mvnw -f case-studies/ride-dispatch/pom.xml -B clean verify` | 0 | PASS, 10 tests. Finished 2026-12-29T18:11:30Z |
| `./mvnw -f case-studies/ride-dispatch/pom.xml -B verify -Pintegration` after clean | 0 | PASS, Surefire 10, Failsafe 6. Finished 2026-12-29T18:12:07Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite including ride dispatch 10. Finished 2026-12-29T18:14:59Z |
| Relative Markdown link check | 0 | 146 files, 726 links, 0 missing |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/ride-dispatch/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5444` and `REDIS_HOST_PORT=6380`.

The first integration run failed `staleLocationIsIgnoredAndRadiusBoundaryIsEnforced`: `driver-a` remained at the pickup after the stale update, so the inside-radius ride offered `driver-a` instead of `driver-b`. The test now moves `driver-a` outside the radius before the boundary checks. That first run is not a passed test.

## Test summary

Unit and slice, Surefire:

- `DispatchApiWebTest`: 4
- `SearchBulkheadTest`: 1
- `DomainRulesTest`: 5
- Total: 10, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `RideDispatchIT`: 5
- `RedisOutageIT`: 1
- Total: 6, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 6

Categories:

- Negative: unauthenticated create, rider location write, invalid coordinate, unauthorized ride read, expired offer accept
- Concurrent: two ride creates against one nearby driver; one offer remains
- Retry: location sequence replay is ignored as stale or duplicate
- Isolation: rider-b cannot read rider-a's ride; driver-b cannot read driver-a's offer
- Radius: 1,999 m is offered; 2,001 m stays `REQUESTED`
- Outage: Redis stop still offers from the bounded SQL fallback; rebuild returns 503
- Rebuild: clearing Redis and rebuilding from SQL restores nearby search

## Coverage

Unit-only after `clean verify` at 2026-12-29T18:11:30Z:

- Domain lines 95/101 = 94.1%
- Domain branches 80/112 = 71.4%
- Module lines 194/784 = 24.7%
- Module branches 112/360 = 31.1%

After the passing integration run at 2026-12-29T18:12:07Z:

- Domain lines 96/101 = 95.0%
- Domain branches 83/112 = 74.1%
- Module lines 680/784 = 86.7%
- Module branches 213/360 = 59.2%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health and readiness `UP` on 8094
- Driver-a location at `0,0` accepted
- Ride create `smoke-ride-1` returned id `53e72f96-4af4-4779-a837-8918143ee305`, status `OFFERED`, offered driver `driver-a`
- Rider-b GET returned 404
- Driver-a offer listed the same ride
- Accept returned `ASSIGNED`
- Complete returned `COMPLETED`
- OpenAPI listed location, offers, rides, accept, cancel, complete, and ops routes

Redis stop drill:

- Create `smoke-ride-outage` returned 201, id `96133c47-679f-444f-b510-e55477ea51a9`, offered `driver-a`
- Rebuild during the outage returned 503
- After Redis returned, rebuild indexed 1 driver

Load script:

- `measured_local_elapsed_seconds=2.338`
- 20 ride creates were issued
- These figures are local elapsed times only. They are not a capacity claim

## Status

- Overall: PASS for local unit, integration, smoke, and Redis stop drill
- Blockers: none after the radius-test fixture fix
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL, one Redis, and one local process were used. Coordinates and rides are synthetic. This is not a ride service and does not track real locations.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
