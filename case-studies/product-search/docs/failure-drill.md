# Failure drill — OpenSearch unavailable after create

- Date: 2026-12-28
- Module: `case-studies/product-search`
- Status: PASS. The local Compose drill paused OpenSearch, create still returned 201, search returned 503, diagnostics showed one unpublished outbox row, and after unpause reindex restored the paused product from PostgreSQL.

## Hypothesis

Create still returns `201` while OpenSearch is paused. Search returns `503`. After OpenSearch returns, reindex restores the hits from PostgreSQL.

## Setup

Local Compose PostgreSQL on `127.0.0.1:5438`, Kafka on `127.0.0.1:9095`, and OpenSearch on `127.0.0.1:9200`. Synthetic clients only. The first pause attempt used the default 30 second OpenSearch client timeout, so search hung until curl gave up. The client response timeout was then set to 10 seconds. A later reindex failed because the shared Docker VM disk crossed the OpenSearch high watermark and the cluster blocked index creation. Disk watermarks were then disabled only in this local Compose file, OpenSearch was recreated, and the catalog was reindexed.

## Injection

Pause `product-search-opensearch-1` after the service was healthy.

## Observation

Final drill after the timeout and disk-watermark fixes:

- create of `smoke-pause-4` returned 201, id `4ff40a4b-5a86-4270-8c3f-ed68ce4db11a`
- search during the pause returned 503 with `Search index is unavailable`
- diagnostics during the pause: unpublished 1, searchAvailable false
- after unpause, `POST /api/v1/ops/reindex` returned 200, 26 products, target `products-v1798489550678`
- search for `pad` returned the paused product
- diagnostics after repair: unpublished 0, searchAvailable true

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Create succeeds without OpenSearch | Local Compose drill returned 201 |
| Search returns 503 during the pause | 503 after the 10 second client timeout |
| Reindex after unpause restores hits | Reindex returned 200 and search showed the paused product |

## Rollback

Unpause OpenSearch. Run `POST /api/v1/ops/reindex` if the indexer has not already caught up.

## Evidence

[docs/evidence/2026-12-28-product-search.md](../../../docs/evidence/2026-12-28-product-search.md)
