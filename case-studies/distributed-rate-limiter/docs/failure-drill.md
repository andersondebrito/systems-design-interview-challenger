# Failure drill — Redis unavailable

- Date: 2026-12-28
- Module: `case-studies/distributed-rate-limiter`
- Status: PASS. `RedisOutageIT` passed, and the local Compose drill on 2026-12-28 returned 503 on fail-closed paths and 200 with `X-RateLimit-Fallback: fail-open` on `/api/v1/low-risk`.

## Hypothesis

When Redis cannot answer, a fail-closed admission returns 503. The explicit low-risk policy returns 200 and marks the fallback. After Redis answers again, admissions succeed.

## Setup

Local Compose Redis on loopback, or the Testcontainers integration test. Synthetic client only.

## Injection

Pause the Redis container so the published port stays the same. A stop and start can remap the host port and leave the client on the old address.

## Observation

`RedisOutageIT` pauses Redis, expects 503 on `POST /api/v1/admissions` and `GET /api/v1/sample`, expects 200 and `X-RateLimit-Fallback: fail-open` on `GET /api/v1/low-risk`, then unpauses and waits up to 5 seconds for a 200 admission.

The Compose smoke paused `distributed-rate-limiter-redis-1` and observed:

- fail-closed admission: 503, Problem Details `Rate limiter dependency unavailable`
- fail-open low-risk: 200, `X-RateLimit-Fallback: fail-open`
- after unpause: admission 200

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Fail-closed path returns 503 | Local Compose drill returned 503 |
| Fail-open path continues with a warning header | Local Compose drill returned 200 and `X-RateLimit-Fallback: fail-open` |
| Recovery admits again | After unpause, admission returned 200 |
| Logs omit identity tokens | Warnings record the policy name only |

## Rollback

Unpause Redis. The next successful script call uses the stored bucket, or a full bucket if the key expired or Redis lost memory.

## Evidence

[docs/evidence/2026-12-28-distributed-rate-limiter.md](../../../docs/evidence/2026-12-28-distributed-rate-limiter.md)
