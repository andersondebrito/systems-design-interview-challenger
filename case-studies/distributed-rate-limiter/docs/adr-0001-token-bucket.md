# ADR 0001 — Shared token bucket on one Redis key

- Status: accepted for the local study module
- Date: 2026-12-28

## Context

The limiter must share a burst budget across application instances, admit or deny in one step, and keep identity tied to the authenticated principal. Later designs may add Redis Cluster, replicas, or a local cache of remaining tokens. This module is one service and one Redis primary.

## Decision

- The algorithm is a token bucket. Capacity is the burst. Refill is milli-tokens per second. Cost is whole tokens.
- State lives in one Redis hash: `rl:{principal:policy}` with fields `tokens` and `ts`. The hash tag keeps that key on one slot. The Lua script uses a single key.
- The script reads Redis `TIME`, clamps negative elapsed time to 0, caps elapsed time at the key TTL, refills with integer milli-tokens, consumes cost, and sets `EXPIRE` in the same call.
- Java `TokenBucketMath` mirrors the script for unit tests. Production decisions come from Redis.
- Policies are configuration. Defaults do not depend on a tenant header. Fail-closed is the default for `demo`, `sample`, and `burst`. Fail-open is explicit on `low-risk`.
- The authenticated Basic username is the principal. A client header cannot choose another identity.

## Consequences

- Concurrent clients that share a principal and policy serialize on one Redis key. A no-refill window cannot admit more successes than capacity.
- Lua arithmetic uses IEEE doubles. This module keeps stored integers inside the exact range and documents that limit.
- A Redis restart can drop bucket state and reset a principal to a full bucket.
- Fail-closed paths return `503` when Redis is unavailable. Fail-open continues and records a warning plus a `fail_open` metric.
- Hot keys remain a capacity concern. Splitting one principal across keys would weaken the shared budget.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| Process-local bucket | Each instance would admit its own burst |
| Fixed window counter | Edge bursts can admit almost two windows |
| Sliding window log | More memory per principal |
| Per-instance quota lease | Unused quota sits idle and needs a coordinator |
| Multi-key Lua across policies | Cluster slot assumptions are unnecessary for this study |

## Evidence

See [docs/evidence/2026-12-28-distributed-rate-limiter.md](../../../docs/evidence/2026-12-28-distributed-rate-limiter.md).
