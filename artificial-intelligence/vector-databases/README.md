# Vector databases

Canonical AI module for a synthetic document store with PostgreSQL pgvector and hybrid retrieval. Chapters: 59 primary, then 18 and 33. Lab L13 is an educational in-process model of exact cosine plus tenant, ACL, and deletion filters. It does not prove this service.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a local study module. Documents, tenants, and users are synthetic. The default embedder is a deterministic local fixture with dimension 8 and known geometry. It is not a semantic-quality model. No paid or external embedding API is configured.

## What it does

- `POST /api/v1/documents` stores a document, chunks, source id, version, ACL, vector dimension, and embedding model/version. Admin or owner only.
- `PATCH /api/v1/documents/{id}/acl` replaces the ACL so a later query sees the new permission.
- `DELETE /api/v1/documents/{id}` soft-deletes a document. Later queries do not return it.
- `POST /api/v1/retrieval/query` accepts bounded `topK` (1–20), optional text, optional explicit vector, and mode `exact`, `ann`, or `hybrid`.
- Operator routes: `GET /api/v1/ops/diagnostics`, `POST /api/v1/ops/reembed`, `POST /api/v1/ops/rebuild-index`.

Users: `admin-north`, `owner-north`, `reader-north`, `admin-south`, `reader-south`, `operator`. Tenant comes from the authenticated client. A client `X-Tenant-Id` header is ignored.

## Retrieval rules

Exact mode ranks by pgvector cosine distance after SQL filters for tenant, live rows, ACL membership, and matching model/version/dimension. The service does not take a global topK and then drop unauthorized rows.

ANN mode uses the HNSW cosine index (`m = 16`, `ef_construction = 64`, `ef_search = 40`). Hybrid mode fuses exact vector ranks and lexical ranks with reciprocal rank fusion `k = 60`. Equal scores break ties by document id.

Vectors must be finite, non-zero, and dimension 8. Embeddings from another model or version are rejected. See [docs/adr-0001-pgvector-acl-before-rank.md](docs/adr-0001-pgvector-acl-before-rank.md).

The local fixture maps tokens such as `east`/`axis0` and `north`/`axis1` onto fixed axes, then L2-normalizes. Tests may also send an explicit vector. That fixture is for geometry and authorization checks.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd artificial-intelligence/vector-databases
export POSTGRES_HOST_PORT=5446
docker compose up -d
export POSTGRES_PORT=5446
export POSTGRES_PASSWORD=vectors-local-only
export VECTORS_ADMIN_NORTH_PASSWORD=replace-local-admin-north
export VECTORS_OWNER_NORTH_PASSWORD=replace-local-owner-north
export VECTORS_READER_NORTH_PASSWORD=replace-local-reader-north
export VECTORS_ADMIN_SOUTH_PASSWORD=replace-local-admin-south
export VECTORS_READER_SOUTH_PASSWORD=replace-local-reader-south
export VECTORS_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8096`. It refuses to start if a synthetic password is blank or if the `vector` extension is missing. Host port 5432 was already in use on the verification machine, so the smoke uses 5446.

Compose image: `pgvector/pgvector:1.0.0-pg18`.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"sourceId":"doc-east","title":"East fixture","body":"east axis0 synthetic note","acl":["admin-north","reader-north"],"vector":[1,0,0,0,0,0,0,0]}' \
  http://127.0.0.1:8096/api/v1/documents

curl -sS -u reader-north:replace-local-reader-north \
  -H 'Content-Type: application/json' \
  -d '{"vector":[1,0,0,0,0,0,0,0],"topK":3,"mode":"exact"}' \
  http://127.0.0.1:8096/api/v1/retrieval/query

curl -sS -u reader-north:replace-local-reader-north \
  -H 'Content-Type: application/json' \
  -d '{"text":"east axis0","vector":[1,0,0,0,0,0,0,0],"topK":3,"mode":"hybrid"}' \
  http://127.0.0.1:8096/api/v1/retrieval/query
```

A south reader must not see north documents:

```bash
curl -sS -u reader-south:replace-local-reader-south \
  -H 'Content-Type: application/json' \
  -d '{"vector":[1,0,0,0,0,0,0,0],"topK":3,"mode":"exact"}' \
  http://127.0.0.1:8096/api/v1/retrieval/query
```

## Failure drill

Stop PostgreSQL, or start the process against PostgreSQL without pgvector. Retrieval must fail clearly. See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f artificial-intelligence/vector-databases/pom.xml -B verify
./mvnw -f artificial-intelligence/vector-databases/pom.xml -B verify -Pintegration
```

Integration tests start a real `pgvector/pgvector:1.0.0-pg18` container. They do not mock PostgreSQL or pgvector.

## Index updates, re-embedding, and storage

HNSW updates as chunks are inserted. Soft delete leaves chunk rows in place; queries join live documents only. `POST /api/v1/ops/rebuild-index` reindexes `chunks_embedding_hnsw_idx`. A model, version, or dimension change needs re-embedding through `POST /api/v1/ops/reembed` and, if the dimension changes, a new Flyway migration. Mixed embeddings are never compared.

Storage assumption, not a measurement: 8 float4 values are 32 bytes plus PostgreSQL overhead. One million chunks would be on the order of tens of megabytes of raw vectors, plus HNSW graph memory. Treat that as a study estimate.

## Retrieval security

Authorization is enforced in SQL before ranking. Tenant comes from the authenticated principal. Deleted documents and revoked ACL entries disappear from the next query. Metrics labels stay coarse and do not include document text or vectors.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 20 queries per second at peak on one local process
- exact query p99 under 200 ms for a few hundred synthetic chunks
- one PostgreSQL with pgvector and one application process

Limits:

- Local fixture embeddings only. Not a semantic model.
- Dimension is fixed at 8 in this increment.
- Re-embed is bounded to 200 live documents.
- ANN recall depends on the synthetic set and index settings. No production recall claim.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Admin -->|HTTP basic| API[Vector API]
  Reader -->|HTTP basic| API
  API --> Fixture[Local fixture embedder]
  API --> PG[(PostgreSQL pgvector)]
  PG --> Exact[Exact cosine after ACL filter]
  PG --> ANN[Optional HNSW]
  PG --> Lex[Lexical tsvector]
  Exact --> Hybrid[RRF hybrid]
  Lex --> Hybrid
```

```mermaid
sequenceDiagram
  participant Reader
  participant API
  participant PG as PostgreSQL pgvector
  Reader->>API: POST /api/v1/retrieval/query
  API->>API: Authenticate and resolve tenant
  API->>PG: Filter tenant, ACL, deletion, model
  PG->>PG: Rank remaining chunks by cosine
  PG-->>API: topK live authorized hits
  API-->>Reader: 200 hits
```
