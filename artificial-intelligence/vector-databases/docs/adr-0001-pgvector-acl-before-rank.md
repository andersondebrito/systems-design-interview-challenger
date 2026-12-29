# ADR 0001 — pgvector exact cosine with ACL filters before ranking

## Status

Accepted for the local study module.

## Context

The module stores synthetic documents and retrieves them with PostgreSQL pgvector. Lab L13 shows exact cosine plus tenant, ACL, and deletion filters in process. This service must keep those filters in SQL and use a real vector extension.

## Decision

- Pin `pgvector/pgvector:1.0.0-pg18` (PostgreSQL 18.7, extension `vector` 1.0.0).
- Store `vector(8)` chunks with model `local-fixture` version `1`.
- Default embeddings come from a deterministic local fixture. The fixture is not a semantic-quality model. No paid or external embedding API is configured.
- Filter `tenant_id`, `deleted_at IS NULL`, ACL membership, and matching model/version/dimension before cosine ranking.
- Exact mode disables index and bitmap scans so ranking is a sequential cosine baseline.
- Optional ANN mode uses the HNSW cosine index with `m = 16`, `ef_construction = 64`, and `hnsw.ef_search = 40`.
- Hybrid mode fuses exact vector ranks and lexical `ts_rank` ranks with reciprocal rank fusion `k = 60`. Equal RRF scores break ties by document id.

## Consequences

- Exact search is the correctness baseline. ANN may miss neighbors; recall is measured only against that baseline on a synthetic set.
- Changing the embedding model or dimension requires a new migration or re-embedding. Mixed models are never compared.
- HNSW updates as rows change. A rebuild route exists for operator maintenance.
- The fixture geometry is useful for tests. It does not measure language understanding.
