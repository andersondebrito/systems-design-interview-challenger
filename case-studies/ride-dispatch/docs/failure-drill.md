# Failure drill — Redis unavailable during nearby search

- Date: 2026-12-29
- Module: `case-studies/ride-dispatch`
- Status: PASS. The local Compose drill stopped Redis, create still returned 201 and offered `driver-a` from the bounded SQL fallback, rebuild returned 503, and after Redis returned rebuild indexed 1 driver.

## Hypothesis

Create still returns `201` and offers a nearby driver while Redis is stopped, using the bounded SQL fallback. Index rebuild returns `503`. After Redis returns, rebuild restores the derived index from SQL.

## Setup

Local Compose PostgreSQL on `127.0.0.1:5444` and Redis on `127.0.0.1:6380`. Synthetic clients only. `driver-a` posted a fresh location at `0,0`.

## Injection

Stopped `ride-dispatch-redis-1` after the service was healthy.

## Observation

- create of `smoke-ride-outage` returned 201, id `96133c47-679f-444f-b510-e55477ea51a9`, status `OFFERED`, offered driver `driver-a`
- rebuild during the outage returned 503 with detail `Geo index rebuild failed`
- after Redis returned, rebuild indexed 1 driver
- diagnostics reported `redisAvailable: true`

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Create succeeds without Redis | Local Compose drill returned 201 |
| Nearby offer uses SQL fallback | Offered `driver-a` |
| Rebuild fails while Redis is down | Rebuild returned 503 |
| Rebuild succeeds after Redis returns | Indexed 1 driver |

## Rollback

Start Redis again and call `POST /api/v1/ops/rebuild-index` as the operator.

## Evidence

[docs/evidence/2026-12-29-ride-dispatch.md](../../../docs/evidence/2026-12-29-ride-dispatch.md)
