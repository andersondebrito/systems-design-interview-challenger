# Evidence — Product search

- Date: 2026-12-28
- Operator: local agent run
- Git revision: working tree on `afe52e5`, not committed
- Scope: `case-studies/product-search`

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2
- Images: `postgres:18.7`, `apache/kafka:4.4.0`, `opensearchproject/opensearch:3.10.1`
- Spring Boot: 4.2.1
- OpenSearch Java client: 3.10.0
- OpenSearch Testcontainers: 4.1.1

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f case-studies/product-search/pom.xml -B verify` first compile | 1 | FAIL. OpenSearch Java client 3.10.0 rejected `pit` lambda and `targetIndexes`. Finished 2026-12-28T20:18:37Z |
| `./mvnw -f case-studies/product-search/pom.xml -B verify` after the client fix | 1 | FAIL, 8 tests passed. Domain line coverage 0.67, gate 0.80. Finished 2026-12-28T20:19:49Z |
| `./mvnw -f case-studies/product-search/pom.xml -B verify` first passing unit run | 0 | PASS, 9 tests. Finished 2026-12-28T20:20:04Z |
| `./mvnw -f case-studies/product-search/pom.xml -B verify -Pintegration` first passing integration run | 0 | PASS, Surefire 9, Failsafe 7. Finished 2026-12-28T20:21:40Z |
| Local Compose smoke on `127.0.0.1:8088` | 0 | PASS |
| OpenSearch pause drill, first run | 1 then 0 | Search hung on the default 30 s client timeout. After a 10 s timeout, search returned 503. Reindex then failed because the Docker VM disk crossed the OpenSearch high watermark. Disk watermarks were disabled only in local Compose, OpenSearch was recreated, and the later drill passed |
| `scripts/load-search.sh` | 0 | `measured_local_elapsed_seconds=5.050`, 20 creates, 20 searches |
| `./mvnw -f case-studies/product-search/pom.xml -B clean verify` after timeout, worker, and adapter fixes | 0 | PASS, 9 tests. Finished 2026-12-28T20:26:07Z |
| `./mvnw -f case-studies/product-search/pom.xml -B verify -Pintegration` after those fixes | 0 | PASS, Surefire 9, Failsafe 7. Finished 2026-12-28T20:27:30Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite 27 + 12 + 10 + 10 + 11 + 9 + 9 + 9. Finished 2026-12-28T20:29:01Z |
| Relative Markdown link check | 0 | 110 files, 514 links, 0 missing |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f case-studies/product-search/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5438`, `KAFKA_HOST_PORT=9095`, and `OPENSEARCH_HOST_PORT=9200`.

## Test summary

Unit and slice, Surefire:

- `SearchApiWebTest`: 4
- `DomainRulesTest`: 5
- Total: 9, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `ProductSearchIT`: 6
- `OpenSearchOutageIT`: 1
- Total: 7, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 7
- Elapsed on the last passing integration run: 01:18 Maven total

Categories:

- Negative: unauthenticated create, reader create, invalid SKU/query/cursor, raw DSL characters, missing product
- Concurrent: two creates keep distinct products
- Retry: duplicate `Idempotency-Key`, duplicate event, stale update ignored
- Isolation: cross-tenant search and get denied; visibility revocation re-checked at read
- Projection: delete then old replay does not resurrect
- Reindex: alias swap preserves the expected hit
- OpenSearch: pause returns 503 on search; writes still commit; repair restores hits
- Search: query, category filter, and facet counts match indexed products

## Coverage

Unit-only after clean `jacoco.exec` at 2026-12-28T20:26:07Z:

- Domain lines 131/134 = 97.8%
- Domain branches 97/116 = 83.6%
- Module lines 214/947 = 22.6%
- Module branches 126/309 = 40.8%

After the passing integration run at 2026-12-28T20:27:30Z:

- Domain lines 133/134 = 99.3%
- Domain branches 99/116 = 85.3%
- Module lines 790/947 = 83.4%
- Module branches 213/309 = 68.9%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

Latest successful run after the timeout and disk-watermark fixes:

- Health and readiness `UP` on 8088
- Unauthenticated search returned 401
- Create `smoke-notebook-1` returned id `a2528cb3-7f64-47fa-a8b2-1b25e2088412`
- Retry returned the same id
- Search for `notebook` with category `office` returned that product and facet `office`
- `reader-b` saw the public notebook and did not see the tenant ledger
- Reader create returned 403
- Raw DSL query returned 400
- OpenAPI listed products, search, and ops routes
- Application logs did not contain product names or descriptions

OpenSearch pause drill, final run:

- Create `smoke-pause-4` returned 201, id `4ff40a4b-5a86-4270-8c3f-ed68ce4db11a`
- Search during the pause returned 503
- Diagnostics during the pause: unpublished 1, searchAvailable false
- After unpause, reindex returned 200 with 26 products and target `products-v1798489550678`
- Search for `pad` returned the paused product
- Diagnostics after repair: unpublished 0, searchAvailable true

Load script:

- `measured_local_elapsed_seconds=5.050`
- These figures are local elapsed times only. They are not a capacity claim

## Status

- Overall: PASS for local unit, integration, and smoke
- Blockers: none for those commands after the timeout and local disk-watermark fixes
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. One PostgreSQL, one Kafka broker, one OpenSearch node, and one local process were used. OpenSearch security and disk watermarks are disabled only in the isolated local Compose file. PIT cursors expire after 1 minute and are lost if the node restarts. Search is eventually consistent. No p95/p99 was measured.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
- Relative Markdown links after the index updates: 110 files, 514 links, 0 missing
