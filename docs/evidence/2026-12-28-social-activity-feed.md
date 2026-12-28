# Evidence — Social activity feed

- Date: 2026-12-28
- Operator: local agent run
- Git revision: working tree on `a4bf009`, not committed
- Scope: `case-studies/social-activity-feed`

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2
- Images: `postgres:18.7`, `redis:8.10.5`, `apache/kafka:4.4.0`
- Spring Boot: 4.2.1

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f case-studies/social-activity-feed/pom.xml -B verify` first passing unit run | 0 | PASS, 9 tests. Finished 2026-12-28T20:02:54Z |
| `./mvnw -f case-studies/social-activity-feed/pom.xml -B verify -Pintegration` first passing integration run | 0 | PASS, Surefire 9, Failsafe 9. Finished 2026-12-28T20:03:40Z |
| Local Compose smoke on `127.0.0.1:8087` | 0 | PASS |
| Kafka pause drill, first run | 1 then 0 | First script failed because zsh `PPID` is read-only after Kafka was paused. Continued drill unpaused Kafka and recovered. PASS |
| `scripts/load-feed.sh` first run | 0 | `measured_local_elapsed_seconds=6.976`, 20 post calls, 20 feed reads |
| `./mvnw -f case-studies/social-activity-feed/pom.xml -B verify` after smoke, clean JaCoCo | 0 | PASS, 9 tests. Finished 2026-12-28T20:06:21Z |
| `./mvnw -f case-studies/social-activity-feed/pom.xml -B verify -Pintegration` after adding the concurrent test | 1 | FAIL, Failsafe 10, errors 1. `Set.of` rejected the two identical post ids. Finished 2026-12-28T20:08:19Z |
| `./mvnw -f case-studies/social-activity-feed/pom.xml -B clean verify` after the assertion fix | 0 | PASS, 9 tests. Finished 2026-12-28T20:08:44Z |
| `./mvnw -f case-studies/social-activity-feed/pom.xml -B verify -Pintegration` after the assertion fix | 0 | PASS, Surefire 9, Failsafe 10. Finished 2026-12-28T20:09:23Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite 27 + 12 + 10 + 10 + 11 + 9 + 9. Finished 2026-12-28T20:10:24Z |
| Local Compose smoke, Kafka drill, and load script after the concurrent-insert fix | 0 | PASS. Load `measured_local_elapsed_seconds=5.144` |
| Relative Markdown link check | 0 | 103 files, 475 links, 0 missing |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/social-activity-feed/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5437`, `REDIS_HOST_PORT=6380`, and `KAFKA_HOST_PORT=9094`.

## Test summary

Unit and slice, Surefire:

- `FeedApiWebTest`: 4
- `DomainRulesTest`: 5
- Total: 9, failures 0, errors 0, skipped 0

Integration, Failsafe, after the concurrent test:

- `SocialActivityFeedIT`: 9
- `RedisOutageIT`: 1
- Total: 10, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 10
- Elapsed on the last passing integration run: 37.203 s Maven total

Categories:

- Negative: unauthenticated create, invalid post, missing post, non-author delete
- Concurrent: two followers follow the same author; two creates with the same idempotency key return one post
- Retry: duplicate `Idempotency-Key`, duplicate and reordered events, fan-out after an injected crash
- Isolation: unfollow, block, private account, and delete hide posts at read
- Pagination: merged chronological cursor walk keeps original posts when a newer insert arrives
- Fan-out: PUSH inbox rows, PULL celebrity posts, batch size bound on a 25-follower set
- Cache: Redis stop falls back to PostgreSQL
- Kafka: at-least-once apply stays idempotent through the consumer inbox

## Coverage

Unit-only after clean `jacoco.exec` at 2026-12-28T20:08:44Z:

- Domain lines 96/108 = 88.9%
- Domain branches 53/74 = 71.6%
- Module lines 162/755 = 21.5%
- Module branches 81/266 = 30.5%

After the passing integration run at 2026-12-28T20:09:23Z:

- Domain lines 103/108 = 95.4%
- Domain branches 60/74 = 81.1%
- Module lines 697/755 = 92.3%
- Module branches 185/266 = 69.5%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

Latest run after the concurrent-insert fix, against leftover Compose volume data from the earlier smoke:

- Health and readiness `UP` on 8087
- Unauthenticated feed returned 401
- `client-b` followed `client-a`
- Create `smoke-post-b1` returned id `b6f27ae9-2b18-4eb4-8681-40ca4d65dc00`
- Follower feed showed that post after fan-out
- Retry returned the same id
- Unfollow hid the feed
- Non-author delete returned 404
- OpenAPI listed follows, posts, feed, blocks, and visibility
- Application logs did not contain `hello feed` or `during pause`

Kafka pause drill:

- Create `smoke-post-pause-2` returned 201, id `6ad5449f-1680-4f29-9faa-b96dbf8739e8`
- Unpublished outbox count was 1
- Follower feed during the pause did not show the paused post
- After unpause, unpublished count became 0
- The first follower read was a cache hit of version 25 without the paused post
- The next uncached read showed the paused post at version 26

Load script:

- First run: `measured_local_elapsed_seconds=6.976`
- Second run: `measured_local_elapsed_seconds=5.144`
- The second run reused keys `load-post-1` through `load-post-20` against leftover rows, so those creates were idempotent retries
- These figures are local elapsed times only. They are not a capacity claim

## Status

- Overall: PASS for local unit, integration, and smoke
- Blockers: none for those commands
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL, one Redis, one Kafka broker, and one local process were used. There is no recommender. Projection rebuild is documented and was not executed as a separate drill. No p95/p99 was measured.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
- Relative Markdown links after the index updates: 103 files, 475 links, 0 missing
