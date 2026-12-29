# Redis

Study index for chapters 14–19. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Cache, counters, and stampede control. The pinned image is `redis:8.10.5`. Canonical Redis usage lives in the case studies linked below. This folder stays an index.

## Prerequisite

Databases.

## Concept checklist

- Decide whether Redis is a cache or a source of truth.
- Version cache entries so a stale fill cannot overwrite a newer invalidation.
- Protect a hot key from a stampede with a single filler or a short lock plus TTL.
- Set TTLs and memory bounds.
- Do not treat the quarantined fixed-window script as a token bucket.

## Labs and projects

- Labs: L02 versioned cache and L03 token bucket in [labs/legacy/Labs.java](../labs/legacy/Labs.java). The Lua file under the quarantined recipe is a fixed window and is NOT RUN.
- Projects: The URL shortener uses Redis as a read-through cache with TTL and invalidation: [case-studies/url-shortener](../case-studies/url-shortener/README.md). The distributed rate limiter stores token buckets in Redis with one Lua script: [case-studies/distributed-rate-limiter](../case-studies/distributed-rate-limiter/README.md). The social activity feed caches only the first page and re-authorizes on a hit: [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.md). Ride dispatch uses Redis GEO as a derived nearby-driver index and falls back to PostgreSQL: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md). L02 and L03 remain in-memory models, not those services.

## Independent exercise

A product page key expires and 200 requests miss at once. Each miss queries the database. Design a single-flight fill: who loads, what the others wait for, and what happens if the filler crashes before writing the cache.

## Trade-off or error scenario

A long TTL cuts database load and serves stale data. A short TTL keeps data fresher and raises stampede risk unless fills are coalesced.

## Sources

- [Redis develop documentation](https://redis.io/docs/latest/develop/) — verified 2026-12-28.
- [Redis licenses](https://redis.io/legal/licenses/) — Redis Open Source 8 is tri-licensed. See [docs/THIRD-PARTY.md](../docs/THIRD-PARTY.md).

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
