# RAG

Canonical AI module for a synthetic knowledge base with grounded answers. Chapters: 60 primary, then 59 and 33. Lab L13 is an educational in-process model of exact cosine plus tenant, ACL, and deletion filters. It does not prove this service.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a local study module. Documents, tenants, and users are synthetic. The default embedder is a deterministic local fixture with dimension 8. The default answer provider is an extractive stub. Neither is a semantic model or an LLM. The optional real provider stays off and requires explicit operator consent. No paid or external API is called.

The retrieval approach follows the vector-databases module by design: local fixture embeddings, pgvector cosine, and ACL filters before ranking. This module builds independently and does not depend on `artificial-intelligence/vector-databases`.

## What it does

- `POST /api/v1/knowledge/documents` stores a document, stable chunks, source id, version, ACL, and embedding model/version. Admin or owner only.
- `PATCH /api/v1/knowledge/documents/{id}/acl` replaces the ACL so a later ask sees the new permission.
- `DELETE /api/v1/knowledge/documents/{id}` soft-deletes a document. Later asks do not retrieve it.
- `POST /api/v1/ask` accepts a bounded query (max 500 characters) and `topK` (1–8). The response is `answer`, `citations` with chunk/document/source IDs and locations, and `abstained`.
- Operator route: `GET /api/v1/ops/diagnostics`.

Users: `admin-north`, `owner-north`, `reader-north`, `admin-south`, `reader-south`, `operator`. Tenant comes from the authenticated client. A client `X-Tenant-Id` header is ignored.

## Grounding, chunking, and prompt rules

Chunks use a documented character bound of 240 characters and at most 8 chunks. The study assumption is 4 characters per token, so one chunk is about 60 tokens. Chunk IDs are stable UUIDs derived from tenant, source, version, and ordinal. Locations look like `doc-east#0`.

Retrieval ranks pgvector cosine distance after SQL filters for tenant, live rows, ACL membership, and matching model/version/dimension. The service does not take a global topK and then drop unauthorized rows.

Prompt assembly keeps `system`, `user`, and `data` separate. Retrieved text is untrusted. The extractive stub does not execute instructions found in the query or in a document. A grounded answer must cite retrieved chunk IDs. Missing evidence, conflicting facts, timeout, or context budget overflow returns `abstained: true` with no citations.

See [docs/adr-0001-grounded-extractive-rag.md](docs/adr-0001-grounded-extractive-rag.md).

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd artificial-intelligence/rag
export POSTGRES_HOST_PORT=5448
docker compose up -d
export POSTGRES_PORT=5448
export POSTGRES_PASSWORD=rag-local-only
export RAG_ADMIN_NORTH_PASSWORD=replace-local-admin-north
export RAG_OWNER_NORTH_PASSWORD=replace-local-owner-north
export RAG_READER_NORTH_PASSWORD=replace-local-reader-north
export RAG_ADMIN_SOUTH_PASSWORD=replace-local-admin-south
export RAG_READER_SOUTH_PASSWORD=replace-local-reader-south
export RAG_OPERATOR_PASSWORD=replace-local-operator
export RAG_REAL_PROVIDER_ENABLED=false
export RAG_REAL_PROVIDER_CONSENT=false
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8097`. It refuses to start if a synthetic password is blank or if the `vector` extension is missing. Host port 5432 was already in use on the verification machine, so the smoke uses 5448.

Compose image: `pgvector/pgvector:1.0.0-pg18`.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"sourceId":"doc-east","title":"East fixture","body":"east code is EAST-17","acl":["admin-north","reader-north"]}' \
  http://127.0.0.1:8097/api/v1/knowledge/documents

curl -sS -u reader-north:replace-local-reader-north \
  -H 'Content-Type: application/json' \
  -d '{"query":"What is the east code?","topK":3}' \
  http://127.0.0.1:8097/api/v1/ask
```

A south reader must not see north documents:

```bash
curl -sS -u reader-south:replace-local-reader-south \
  -H 'Content-Type: application/json' \
  -d '{"query":"What is the east code?","topK":3}' \
  http://127.0.0.1:8097/api/v1/ask
```

## Evaluation

`RagEvalIT` runs 17 synthetic cases: answerable, unanswerable, conflicting evidence, distractor, unauthorized, injection, deleted, revoked, and cross-tenant. Metrics use exact denominators:

- retrieval recall@K: mean over answerable cases whose expected source should appear in the authorized topK
- citation validity: cited answers whose citation IDs are a subset of retrieved chunk IDs, divided by cited answers
- abstention accuracy: cases whose `abstained` flag matches the fixture, divided by 17

The local fixture and extractive stub are deterministic and non-semantic. These numbers are not LLM quality scores. No LLM-as-judge run was performed. The optional real provider test is **NOT RUN**.

## Failure drill

Stop PostgreSQL, or start the process against PostgreSQL without pgvector. Ask must fail clearly. See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f artificial-intelligence/rag/pom.xml -B verify
./mvnw -f artificial-intelligence/rag/pom.xml -B verify -Pintegration
```

Integration tests start a real `pgvector/pgvector:1.0.0-pg18` container. They do not mock PostgreSQL or pgvector. Fake provider tests stay separate from any real LLM test.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 10 asks per second at peak on one local process
- ask p99 under 300 ms for a few hundred synthetic chunks
- one PostgreSQL with pgvector and one application process

Limits:

- Local fixture embeddings and extractive stub only. Not a semantic model or LLM.
- Dimension is fixed at 8 in this increment.
- Spring AI is not used. A compatible BOM was not required for the default fakes.
- Real provider remains disabled. No external transmission without operator consent.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN. Real provider test NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Admin -->|HTTP basic| API[RAG API]
  Reader -->|HTTP basic| API
  API --> Fixture[Local fixture embedder]
  API --> PG[(PostgreSQL pgvector)]
  PG --> Filter[ACL and deletion filter]
  Filter --> Rank[Exact cosine topK]
  Rank --> Prompt[System / user / data]
  Prompt --> Stub[Extractive stub]
  Stub --> Answer[Answer + citations + abstained]
```

```mermaid
sequenceDiagram
  participant Reader
  participant API
  participant PG as PostgreSQL pgvector
  participant Stub as Extractive stub
  Reader->>API: POST /api/v1/ask
  API->>API: Authenticate and resolve tenant
  API->>PG: Filter tenant, ACL, deletion, model
  PG->>PG: Rank remaining chunks by cosine
  PG-->>API: authorized topK chunks
  API->>Stub: system, user, untrusted data
  Stub-->>API: answer, citation IDs, or abstain
  API-->>Reader: 200 grounded or abstained response
```
