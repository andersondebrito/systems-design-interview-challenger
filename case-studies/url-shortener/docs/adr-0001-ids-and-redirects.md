# ADR 0001 — Short-code allocation and redirect caching

- Status: accepted for the local study module
- Date: 2026-12-28

## Context

The shortener must mint collision-resistant codes, allow a caller-owned alias, and redirect to a destination that can change. A later design may shard by code or place a CDN in front. This module is one service.

## Decision

- Generated codes are random base62 strings of length 8 from `SecureRandom`. The database primary key is the uniqueness check. Allocation retries at most 5 times.
- A custom alias occupies the same unique code namespace. Two owners cannot share an alias.
- Redirects use HTTP 302 and `Cache-Control: private, no-store`. Destinations are mutable, so a browser or CDN must not keep a long-lived redirect.
- Redis is a read-through cache. Positive TTL is the lesser of 30 seconds and the remaining lifetime. A missing code is cached for 2 seconds. Delete and update delete the cache key. If Redis is down, the service reads PostgreSQL with a 200 ms Redis timeout.
- Idempotent create uses `Idempotency-Key` scoped to the authenticated owner.

## Consequences

- Random codes do not leak creation order. They need a uniqueness retry.
- A deterministic hash of the destination would make identical URLs share a code and would couple owners. That option was rejected.
- A sequential ID encoded as base62 is shorter to reason about and easier to enumerate. That option was rejected for this study service.
- The stale window after a missed invalidation is at most the positive TTL, 30 seconds, unless the entry expires sooner.
- Negative caching can hide a just-created code for at most 2 seconds if the create path fails to delete the negative entry. Create deletes that key.
- Sharding by `hash(code)` and a CDN are described only. They are not deployed. A CDN in front of this API would have to honor `no-store` or the mutable destination would be served stale.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| 301 redirect | Browsers cache 301 aggressively, which fights mutable destinations |
| Hash of the destination | Cross-owner collision and no private alias |
| Redis as the source of truth | A cache outage would lose links |

## Evidence

See [docs/evidence/2026-12-28-url-shortener.md](../../../docs/evidence/2026-12-28-url-shortener.md).
