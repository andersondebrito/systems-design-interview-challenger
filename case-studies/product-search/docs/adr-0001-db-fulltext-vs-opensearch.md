# ADR 0001 — PostgreSQL full-text versus OpenSearch projection

- Status: accepted for the local study module
- Date: 2026-12-28

## Context

Product search needs analyzed text, category filters, facet counts, and stable pagination. PostgreSQL can answer `ILIKE` or `tsvector` queries against the catalog. OpenSearch can rank analyzed text and keep a derived index. The catalog still has to remain the source of truth, and ACL checks still have to survive a stale index.

## Decision

- Store products, versions, tombstones, idempotency, outbox, inbox, and projection state in PostgreSQL.
- Project live products into OpenSearch through a transactional outbox and Kafka.
- Filter tenant and ACL in the OpenSearch query before ranking, then re-check the catalog at read.
- Ignore stale or duplicate events by monotonic product version. Keep a tombstone so an old event cannot resurrect a deleted document.
- Paginate with PIT and `search_after` on `_score desc, productId asc`.
- Rebuild by writing a new index and swapping the `products` alias, then catch up from the catalog.

## Consequences

- Create returns before search can see the product.
- Search can lag, and the freshness payload reports catalog versus indexed version.
- OpenSearch downtime returns `503` on search. Writes still commit.
- A PIT cursor expires after 1 minute and is lost if the node restarts.
- Local Compose disables OpenSearch security only on loopback.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| PostgreSQL `ILIKE` only | No analyzed ranking, weak facet support, and scans grow with catalog size |
| PostgreSQL `tsvector` as the only search path | Adequate for a small catalog, but this case study is about a derived search projection, alias swap, and indexer versioning |
| Trust the index for ACL | A delayed visibility change or delete could leak a restricted product |
| Offset pagination | Deep pages drift and become expensive |
| Client-supplied OpenSearch DSL | Unbounded query cost and injection of unexpected clauses |

## Evidence

See [docs/evidence/2026-12-28-product-search.md](../../../docs/evidence/2026-12-28-product-search.md).
