# Evidence — Vector databases

- Date: 2026-12-29
- Operator: local agent run
- Git revision: working tree on `a670b0c`, not committed
- Scope: `artificial-intelligence/vector-databases`

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2
- Image: `pgvector/pgvector:1.0.0-pg18`, digest `sha256:63e9cea029fb69c2afb405eadc3e39e40d0619028d7745d203c04fd3352d3f2d`
- Observed database: PostgreSQL 18.7, extension `vector` 1.0.0
- Spring Boot: 4.2.1

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f artificial-intelligence/vector-databases/pom.xml -B verify` first run | 1 | FAIL. Surefire 8 tests passed. JaCoCo domain line coverage 0.76, below 0.80. Finished 2026-12-29T20:03:27Z |
| `./mvnw -f artificial-intelligence/vector-databases/pom.xml -B verify` after domain tests | 0 | PASS, 9 tests. Finished 2026-12-29T20:03:50Z |
| `./mvnw -f artificial-intelligence/vector-databases/pom.xml -B verify -Pintegration` | 0 | PASS, Surefire 9, Failsafe 8. Finished 2026-12-29T20:04:14Z |
| Local Compose smoke on `127.0.0.1:8096` | 0 | PASS |
| PostgreSQL stop drill, first attempt | 0 | Query returned 500. Health 503. Not accepted as the documented drill result |
| PostgreSQL stop drill after 503 handler | 0 | PASS. Query 503 Problem Details. Finished during the 20:06Z smoke |
| Start against `postgres:18.7` without pgvector | 1 | PASS for the drill. Flyway failed: `extension "vector" is not available` |
| `./mvnw -f artificial-intelligence/vector-databases/pom.xml -B verify -Pintegration` after handler fix | 0 | PASS, Surefire 9, Failsafe 8. Finished 2026-12-29T20:07:18Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite including vector databases 9. Finished 2026-12-29T20:10:15Z |
| `./mvnw -f artificial-intelligence/vector-databases/pom.xml -B clean verify` | 0 | PASS, 9 tests. Finished 2026-12-29T20:10:38Z |
| `./mvnw -f artificial-intelligence/vector-databases/pom.xml -B verify -Pintegration` after clean | 0 | PASS, Surefire 9, Failsafe 8. Finished 2026-12-29T20:11:09Z |
| Relative Markdown link check | 0 | 155 files, 785 links, 0 missing |
| Dockerfile image build |  | NOT RUN |
| `./mvnw -f artificial-intelligence/vector-databases/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |
| Separate ANN latency benchmark |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5446`.

The first unit run is not a passed verification. The first PostgreSQL stop drill is not the documented 503 result.

## Test summary

Unit and slice, Surefire:

- `VectorApiWebTest`: 3
- `LocalFixtureEmbeddingProviderTest`: 1
- `DomainRulesTest`: 5
- Total: 9, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `VectorDatabasesIT`: 8
- Total: 8, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 8

Categories:

- Negative: unauthenticated create, reader write denied, invalid topK, wrong dimension, non-finite query vector, incompatible embedding model
- Concurrent: two creates of the same live source id leave one 201 and one 409
- Isolation: south reader sees only south documents; north reader does not see a nearer unauthorized north document
- Geometry: known vectors rank east ahead of near-east
- Deletion and ACL: deleted and revoked documents are absent from the next query
- Ties: equal cosine scores keep a stable document-id order across two queries
- Hybrid: lexical and vector hits both appear in the fused topK
- ANN: eight synthetic documents, topK 3, compared with the exact baseline. The test asserted a bounded recall value and a non-empty authorized result. It did not log a numeric recall or latency

## Coverage

Unit-only after `clean verify` at 2026-12-29T20:10:38Z:

- Domain lines 137/139 = 98.6%
- Domain branches 102/126 = 81.0%
- Module lines 270/635 = 42.5%
- Module branches 144/261 = 55.2%

After the passing integration run at 2026-12-29T20:11:09Z:

- Domain lines 137/139 = 98.6%
- Domain branches 103/126 = 81.7%
- Module lines 553/635 = 87.1%
- Module branches 182/261 = 69.7%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health `UP` on 8096
- Create of `doc-east` returned 201 with model `local-fixture` version `1` dimension 8
- North reader exact query returned `doc-east` then `doc-near`. It did not return `doc-private`
- Hybrid query returned the same two authorized north documents
- South reader returned only `doc-south`
- Diagnostics: liveDocuments 4, chunks 4, extensionVersion 1.0.0
- OpenAPI listed documents, delete, ACL, retrieval query, diagnostics, reembed, and rebuild-index
- After delete of `doc-east`, the next north query returned only `doc-near`

PostgreSQL stop drill:

- Health and readiness 503 `DOWN`
- Query returned 503 Problem Details: `PostgreSQL pgvector is unavailable`
- After PostgreSQL returned, query 200 and health `UP`

Missing extension drill:

- Application start against plain `postgres:18.7` failed during Flyway
- Error: `extension "vector" is not available`
- Process exit 1. Retrieval was not served

## Status

- Overall: PASS for local unit, integration, smoke, PostgreSQL stop drill, and missing-extension drill
- Blockers: none after the coverage and 503-handler fixes
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. Embeddings are a deterministic local fixture, not a semantic-quality model. ANN recall and latency were not reported as a separate experiment. One PostgreSQL and one local process were used. This is not a production retrieval service
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
