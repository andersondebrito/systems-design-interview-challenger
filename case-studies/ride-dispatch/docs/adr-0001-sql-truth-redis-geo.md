# ADR 0001 — PostgreSQL assignment truth and a derived Redis geospatial index

- Status: accepted for the local study module
- Date: 2026-12-29

## Context

Nearby dispatch needs a fast radius search and a single assignment winner. Redis GEO can answer the search. It cannot be the assignment source of truth if a crash, TTL, or stale member would double-book a driver. Location updates also arrive duplicated or out of order.

## Decision

- PostgreSQL stores drivers, locations, rides, offer generation, and idempotency.
- Partial unique indexes allow one `OFFERED` ride and one `ASSIGNED` ride per driver.
- Offer generation is the fence token. Accept requires a live lease against the injected clock.
- Redis GEO stores only fresh `AVAILABLE` drivers. Search re-validates SQL status, TTL, and Haversine radius.
- A stale or duplicate location sequence is ignored. The stored coordinate does not move backward.
- If Redis is unavailable, nearby search uses a bounded SQL scan. The service does not invent availability from a failed index.
- Rebuild clears Redis and reindexes fresh `AVAILABLE` SQL locations.

## Consequences

- Create can succeed while Redis is down, using the SQL fallback.
- Redis can lag SQL. Search never offers a driver that SQL says is busy, stale, or outside the radius.
- Two concurrent creates can race for one driver. Locks and unique indexes keep one offer.
- An expired offer remains visible as `OFFERED` until cleanup. Accept still denies it.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| Redis as assignment truth | A lost or stale GEO member could hide a free driver or keep a busy one visible |
| Fail closed on Redis outage | The study still has SQL locations and can answer with a bounded scan |
| Offer without SQL re-check | Stale GEO data could offer a driver who already accepted another ride |

## Evidence

See [docs/evidence/2026-12-29-ride-dispatch.md](../../../docs/evidence/2026-12-29-ride-dispatch.md) after the local verification run.
