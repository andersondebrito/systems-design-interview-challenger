# Failure drill — Redis unavailable

- Date: 2026-12-28
- Module: `case-studies/url-shortener`
- Status: PASS. `RedisOutageIT` passed, and the local Compose drill on 2026-12-28 returned 302 with `X-Redirect-Source: database` after Redis was stopped.

## Hypothesis

A redirect still returns 302 from PostgreSQL when Redis is stopped. The response header `X-Redirect-Source` is `database`.

## Setup

Local Compose dependencies on loopback, or the Testcontainers integration test. Synthetic owner only.

## Injection

Stop the Redis container after a link has been created.

## Observation

`RedisOutageIT` stops its Redis container and repeats `GET /r/fallbk1`. The test expects 302 and `X-Redirect-Source: database`.

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Redirect succeeds without Redis | Local Compose drill returned 302 and `X-Redirect-Source: database` |
| No destination is written to the application log | The service logs the code and host only |

## Rollback

Start Redis again. The next miss refills the cache from PostgreSQL.

## Evidence

[docs/evidence/2026-12-28-url-shortener.md](../../../docs/evidence/2026-12-28-url-shortener.md)
