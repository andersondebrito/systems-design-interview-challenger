# OpenSearch

Study index for chapters 14–19, 56–62. Status: **index only**. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Indexing, search, and authorization filters. The pinned image is `opensearchproject/opensearch:3.10.1`. Canonical OpenSearch usage lives in the product search case study linked below. This folder stays an index.

## Prerequisite

Databases and fundamentals of authorization.

## Concept checklist

- Treat the search index as a projection, not the source of truth.
- Apply tenant and ACL filters before returning hits.
- Version documents so a late update cannot revive a deleted record.
- Keep mappings explicit.
- Do not disable security outside an isolated local experiment.

## Labs and projects

- Labs: L13 exact cosine and ACL in [labs/legacy/ai_labs.py](../labs/legacy/ai_labs.py). That lab is an in-process model, not OpenSearch.
- Projects: Product search stores the catalog in PostgreSQL and projects it into OpenSearch through a Kafka outbox: [case-studies/product-search](../case-studies/product-search/README.md). Vector and RAG work stays in [artificial-intelligence/](../artificial-intelligence/README.md). L13 remains an in-process model, not that service.

## Independent exercise

A query returns the top 10 vectors and then drops documents the caller cannot read. The authorized hit is ranked 11th. Explain why post-filtering can return an empty page, and write the filter rule that must run before the top-k cut.

## Trade-off or error scenario

Filtering after retrieval is simpler and can hide authorized results. Filtering first needs the index or the scorer to know the ACL.

## Sources

- [OpenSearch documentation](https://docs.opensearch.org/latest/) — verified 2026-12-28. Product search pins `opensearchproject/opensearch:3.10.1` and `org.opensearch.client:opensearch-java:3.10.0`. Local integration evidence is in [docs/evidence/2026-12-28-product-search.md](../docs/evidence/2026-12-28-product-search.md).

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
