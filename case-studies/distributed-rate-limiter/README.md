# Distributed rate limiter

Canonical case study for an application-side token bucket shared through Redis. Chapters: 38 primary, then 12, 13, and 27. Labs L03, L04, and L08 are educational models. They do not prove this service's Redis Lua path, failover, or filter enforcement.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

## What it does

- `POST /api/v1/admissions` asks a named policy for a decision. Cost is validated from 1 through the policy maximum. An allow returns `200` with remaining tokens. A denial returns `429` with `Retry-After`.
- `GET /api/v1/sample` is a protected endpoint. A filter spends one token on the `sample` policy before the handler runs.
- `GET /api/v1/low-risk` uses the explicit fail-open policy. If Redis is unavailable, the request continues and the response carries `X-RateLimit-Fallback: fail-open`.
- Identity comes from HTTP Basic. The limiter ignores client-supplied identity headers.
- One Redis hash key holds the bucket. A Lua script reads Redis `TIME`, clamps negative elapsed time, refills with fixed-point milli-tokens, consumes cost, and sets TTL in one atomic operation.

There is no SQL schema. The Redis hash fields `tokens` and `ts` are the store. Keys use the format `rl:{principal:policy}` so the hash tag keeps one decision on one slot. The script touches a single key.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/distributed-rate-limiter
docker compose up -d
export RATE_LIMITER_CLIENT_A_PASSWORD=replace-local-client-a
export RATE_LIMITER_CLIENT_B_PASSWORD=replace-local-client-b
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8081`. It refuses to start if a synthetic client password is blank. Compose publishes Redis on loopback only. If host port 6379 is already taken, set `REDIS_HOST_PORT` and `REDIS_PORT` to a free port.

Health: `GET /actuator/health`. Readiness includes Redis.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -d '{"policy":"demo","cost":1}' \
  http://127.0.0.1:8081/api/v1/admissions

# Repeat until the demo bucket is empty, then:
curl -sS -D - -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -d '{"policy":"demo","cost":1}' \
  http://127.0.0.1:8081/api/v1/admissions

curl -sS -u client-a:replace-local-client-a \
  http://127.0.0.1:8081/api/v1/sample
```

A local smoke on 2026-12-28 exhausted `client-a` on `demo` and then observed:

- sixth admission: `429`, `RateLimit-Remaining: 0`, `Retry-After: 1`
- `client-b` on the same policy: `200`, remaining `4`
- `GET /api/v1/sample`: `200`, `RateLimit-Policy: sample`

The two-client deterministic test is `RateLimiterIT.twoClientDemoLeavesTheSecondClientIndependent`: `client-a` received 5 allows and 1 denial; `client-b` still received `200`.

## Policies

Defaults are tenant-independent and live in `application.yml`.

| Policy | Capacity | Refill | Fail mode | Used by |
| --- | --- | --- | --- | --- |
| `demo` | 5 | 1000 milli-tokens/s | closed | admissions API |
| `sample` | 3 | 1000 milli-tokens/s | closed | `/api/v1/sample` |
| `low-risk` | 20 | 5000 milli-tokens/s | open | `/api/v1/low-risk` |
| `burst` | 8 | 0 | closed | concurrency proof |

TTL is bounded to 1..3600 seconds. Capacity is bounded to 1..10000. Principal names match `^[a-z0-9][a-z0-9-]{0,31}$`. Those bounds cap key cardinality for the synthetic clients.

## Context

```mermaid
flowchart LR
  Client --> API[Rate limiter on loopback]
  API --> Redis[(Redis token bucket)]
```

## Admission decision

```mermaid
sequenceDiagram
  participant C as Client
  participant A as API
  participant R as Redis
  C->>A: POST /api/v1/admissions
  A->>A: authenticate Basic principal
  A->>R: EVAL token-bucket.lua on rl:{principal:policy}
  R-->>A: allowed, remaining, retry, limit
  alt allowed
    A-->>C: 200 remaining and rate-limit headers
  else denied
    A-->>C: 429 Retry-After
  else Redis unavailable and fail closed
    A-->>C: 503
  end
```

## Algorithm limits

- Redis Lua numbers are IEEE doubles. Stored values stay inside the exact integer range used by this module.
- Remaining tokens are whole tokens. Fractional milli-tokens can remain after a denial.
- `Retry-After` is whole seconds, rounded up, and at least 1 when refill is positive.
- Negative elapsed time is clamped to 0, so a clock step backward does not mint tokens.
- A Redis restart or failover can lose in-memory bucket state and reset a principal to a full bucket.
- A hot key serializes decisions for one principal and policy on one Redis node. This module does not shard a single bucket.
- There is no global or geo-distributed exact guarantee. One Redis primary owns the decision for a key.

## Comparison

| Design | What it gives | What it costs |
| --- | --- | --- |
| Local token bucket | No network hop | Each process has its own budget |
| Fixed window | Simple counter and TTL | Burst at the window edge |
| Sliding window | Smoother admission | More state or approximate logs |
| Quota allocation | Predictable share per instance | Unused quota sits idle; coordination is extra |
| This Redis token bucket | Shared burst and refill for one key | Redis availability and hot-key latency |

See [docs/adr-0001-token-bucket.md](docs/adr-0001-token-bucket.md).

## Assumptions

These figures are hypothetical study assumptions. They are not measurements.

| Item | Assumption |
| --- | --- |
| Demo policy | 5 token burst, refill 1 token per second |
| Local SLO | A loopback admission completes against one local Redis. No public availability target |
| Redis timeout | 200 ms connect and command timeout |
| Cost | One local Redis. No cloud bill is estimated |
| Cardinality | Two synthetic principals and four policies |

## Limits

- One Redis primary. No cluster, replica, or multi-region deployment.
- Fail-open is limited to the `low-risk` policy.
- Metrics label policy and decision only. Logs omit identity tokens.
- No production guarantee.

## Failure drill

[docs/failure-drill.md](docs/failure-drill.md)

## Demo script

[scripts/demo-two-clients.sh](scripts/demo-two-clients.sh) repeats the two-client curl sequence. It is a local demonstration. The deterministic proof is the integration test.

## Tests

```bash
./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B verify
./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B verify -Pintegration
```

Integration tests start Redis 8.10.5 with Testcontainers.
