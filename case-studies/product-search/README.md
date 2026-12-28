# Product search

Canonical case study for a product catalog with a derived search index. Chapters: 43 primary, then 18, 19, and 22. Labs L02, L10, and L11 are educational models. They do not prove this service's PostgreSQL catalog, Kafka outbox, OpenSearch projection, or PIT cursor.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

PostgreSQL is the source of truth. OpenSearch is a derived projection. Search is eventually consistent. There is no claim of immediate consistency.

## What it does

- `POST /api/v1/products` creates a product. `Idempotency-Key` is required. Only an editor of the caller's tenant may write.
- `PATCH /api/v1/products/{id}` updates a product owned by the caller's tenant. A foreign, missing, or deleted product returns `404`.
- `DELETE /api/v1/products/{id}` tombstones a product owned by the caller's tenant.
- `GET /api/v1/products/{id}` reads the catalog and applies ACL.
- `GET /api/v1/search?q=&category=&cursor=&limit=` searches the derived index. The response includes hits, the next cursor, facet counts, and the freshness policy.

Supporting operator routes: `GET /api/v1/ops/diagnostics`, `POST /api/v1/ops/reindex`, `GET /api/v1/ops/dead-letters`, and `POST /api/v1/ops/dead-letters/{eventId}/replay`.

ACL:

- Tenant comes from the authenticated account row. A client tenant header is ignored.
- `PUBLIC` products are readable by any authenticated user.
- `TENANT` products are readable only by the same tenant.
- Deleted products are hidden.
- Search filters tenant and ACL in OpenSearch before ranking, then re-checks the catalog at read so a permission revocation or delete is honored even if the index still lags.

Query bounds: `q` is at most 80 characters and rejects `{`, `}`, and `"`. The service builds the OpenSearch query. Client-supplied raw DSL is not accepted. Page limit is 1–50, default 20. The cursor is a Base64 URL encoding of `pitId|score|productId`. Sort is `_score desc, productId asc`. Pagination uses a point-in-time plus `search_after`. PIT keep-alive is 1 minute. A cluster or node failure loses PIT data, so the client must start a new search.

Index mapping uses `product_text` (`standard` + `lowercase` + `asciifolding`) for name and description, keywords for ids, SKU, category, tenant, and visibility, an integer for price, and a long for version.

Writes commit the product row and the outbox row in one transaction. The relay publishes `product.created`, `product.updated`, and `product.deleted` with schema version 1, keyed by product id. Kafka delivery is at-least-once. The indexer ignores a stale version, ignores a duplicate version, and keeps a tombstone so an old event cannot resurrect a deleted document. After 3 failed apply attempts the event moves to a dead letter.

A full reindex writes live catalog rows into a new index, swaps the `products` alias, and catch-up applies any catalog row whose projection is behind. See [docs/reindex-runbook.md](docs/reindex-runbook.md).

`201` on create means the catalog and outbox committed. Search can lag until the indexer applies the event.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/product-search
export POSTGRES_HOST_PORT=5438
export KAFKA_HOST_PORT=9095
export OPENSEARCH_HOST_PORT=9200
docker compose up -d
export POSTGRES_PORT=5438
export POSTGRES_PASSWORD=search-local-only
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9095
export OPENSEARCH_HOST=127.0.0.1
export OPENSEARCH_PORT=9200
export SEARCH_EDITOR_A_PASSWORD=replace-local-editor-a
export SEARCH_READER_A_PASSWORD=replace-local-reader-a
export SEARCH_EDITOR_B_PASSWORD=replace-local-editor-b
export SEARCH_READER_B_PASSWORD=replace-local-reader-b
export SEARCH_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8088`. It refuses to start if a synthetic password is blank. Compose publishes PostgreSQL, Kafka, and OpenSearch on loopback only. Host port 5432 was already in use on the verification machine, so the smoke used 5438.

OpenSearch security is disabled only in this isolated local Compose file (`DISABLE_SECURITY_PLUGIN=true`) and only on loopback. Disk allocation watermarks are also disabled only in that Compose file so a shared Docker VM disk cannot block local reindex. Do not copy those settings to a shared cluster.

Health: `GET /actuator/health`. Readiness checks the database. Search returns `503` if OpenSearch is down. Writes still commit.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u editor-a:replace-local-editor-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-notebook-1' \
  -d '{"sku":"SKU-NOTE","name":"Studio notebook","description":"lined notebook","category":"office","priceCents":499,"visibility":"PUBLIC"}' \
  http://127.0.0.1:8088/api/v1/products

curl -sS -u reader-a:replace-local-reader-a \
  "http://127.0.0.1:8088/api/v1/search?q=notebook&category=office&limit=10"

curl -sS -u operator:replace-local-operator \
  http://127.0.0.1:8088/api/v1/ops/diagnostics
```

More queries: [docs/sample-queries.md](docs/sample-queries.md).

## Context

```mermaid
flowchart LR
  Client --> API[Search API on loopback]
  API --> PG[(PostgreSQL catalog)]
  API --> Relay[Outbox relay]
  Relay --> Kafka[(Kafka)]
  Kafka --> Indexer[Indexer]
  Indexer --> OS[(OpenSearch alias products)]
  API --> OS
  API --> PG
```

## Write then search

```mermaid
sequenceDiagram
  participant E as Editor
  participant API as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  participant I as Indexer
  participant S as OpenSearch
  participant U as Reader
  E->>API: POST /api/v1/products
  API->>P: insert product and outbox
  API-->>E: 201
  R->>K: publish product.created key=productId
  K->>I: consume with inbox dedup
  I->>S: upsert if version is newer
  U->>API: GET /api/v1/search?q=notebook
  API->>S: PIT search with ACL filter
  API->>P: re-check catalog ACL
  API-->>U: hits, cursor, facets, freshness
```

## Event contract

Topic `product.events`. Partition key is the product id. Schema version 1. Ordering is per product, not across the topic.

| Field | Meaning |
| --- | --- |
| `eventId` | Stable UUID generated with the outbox row |
| `eventType` | `product.created`, `product.updated`, or `product.deleted` |
| `eventVersion` | `1` |
| `occurredAt` | UTC instant |
| `correlationId` | Request correlation ID |
| `productId` | Product UUID |
| `tenantId` | Owning tenant |
| `productVersion` | Monotonic catalog version |
| `tombstone` | `true` on delete |

## Rebuild and outage

If Kafka is down, creates still commit and search lags. If OpenSearch is down, writes still commit and search returns `503`. After OpenSearch returns, run the reindex runbook. If PostgreSQL is down, requests fail.

Diagnostics: `GET /api/v1/ops/diagnostics` reports unpublished outbox rows, dead letters, catalog version, indexed version, and whether OpenSearch answers ping.

## Assumptions

These figures are hypothetical study assumptions. They are not measurements.

| Item | Assumption |
| --- | --- |
| Query length | 80 characters |
| Page size | 1–50, default 20 |
| PIT keep-alive | 1 minute |
| Indexer retries | 3 attempts, then dead letter |
| Local SLO | A loopback create completes against one local PostgreSQL. Search is asynchronous |
| Cost | One local PostgreSQL, Kafka, and OpenSearch. No cloud bill is estimated |

## Trade-offs

See [docs/adr-0001-db-fulltext-vs-opensearch.md](docs/adr-0001-db-fulltext-vs-opensearch.md).

## Limits

- One process and one of each dependency.
- Single-node OpenSearch with security disabled only for this local experiment.
- No production guarantee.
- PIT cursors expire and are lost if the node restarts.

## Failure drill

[docs/failure-drill.md](docs/failure-drill.md)

## Load script

[scripts/load-search.sh](scripts/load-search.sh) records a local elapsed time. It is not a capacity claim.

## Tests

```bash
./mvnw -f case-studies/product-search/pom.xml -B verify
./mvnw -f case-studies/product-search/pom.xml -B verify -Pintegration
```

Integration tests start PostgreSQL 18.7, Kafka 4.4.0, and OpenSearch 3.10.1 with Testcontainers. They talk to a real OpenSearch process. An in-memory fake is not used as cluster validation.
