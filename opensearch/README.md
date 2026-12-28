# OpenSearch

Study index for chapters 14–19, 56–62. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Indexing, search, and authorization filters. The pinned image for later work is `opensearchproject/opensearch:3.10.1`. No search module is implemented here.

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
- Projects: Planned search module under `opensearch/`. Vector and RAG work stays in [artificial-intelligence/](../artificial-intelligence/README.md). No search subdirectory exists yet.

## Independent exercise

A query returns the top 10 vectors and then drops documents the caller cannot read. The authorized hit is ranked 11th. Explain why post-filtering can return an empty page, and write the filter rule that must run before the top-k cut.

## Trade-off or error scenario

Filtering after retrieval is simpler and can hide authorized results. Filtering first needs the index or the scorer to know the ACL.

## Sources

- [OpenSearch documentation](https://docs.opensearch.org/latest/) — verified 2026-12-28. This is the current docs landing page, not a pin of 3.10.1 behavior. Version-specific mapping claims stay unverified until a module pins them.

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
