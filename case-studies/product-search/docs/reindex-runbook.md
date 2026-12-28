# Reindex runbook

PostgreSQL is the source of truth. OpenSearch is rebuilt from live catalog rows.

## When to reindex

- OpenSearch was down while products changed.
- Dead letters remain after replay.
- Diagnostics show `catalogVersion` ahead of `indexedVersion` after the relay and indexer have drained.
- The alias points at a damaged index.

## Steps

1. Confirm OpenSearch answers on loopback: `curl -sS http://127.0.0.1:9200`.
2. Read diagnostics:

```bash
curl -sS -u operator:replace-local-operator \
  http://127.0.0.1:8088/api/v1/ops/diagnostics
```

3. Start a reindex:

```bash
curl -sS -u operator:replace-local-operator -X POST \
  http://127.0.0.1:8088/api/v1/ops/reindex
```

The service creates `products-v{epochMilli}`, bulk-indexes live catalog rows, publishes remaining outbox rows, swaps the `products` alias, and catch-up upserts any live row whose projection is behind or tombstoned.

4. Catch-up after the swap:

- The relay publishes unpublished outbox rows.
- The indexer applies events with the usual version and tombstone rules.
- Catch-up also writes live catalog rows whose `projection_state` is missing or older than the catalog version.

5. Search again and confirm the expected product ids. A search started before the swap may still hold a PIT on the old index until that PIT expires.

6. If apply failed, list dead letters and replay one event:

```bash
curl -sS -u operator:replace-local-operator \
  http://127.0.0.1:8088/api/v1/ops/dead-letters

curl -sS -u operator:replace-local-operator -X POST \
  http://127.0.0.1:8088/api/v1/ops/dead-letters/EVENT_ID/replay
```

## Constraints

- Do not delete the catalog to repair search.
- Do not point clients at a raw index name. Use the `products` alias.
- Do not treat a successful reindex as immediate consistency for writes that arrive during the rebuild. Those writes still flow through the outbox.
- PIT keep-alive is 1 minute. After a node restart, clients must start a new search.
