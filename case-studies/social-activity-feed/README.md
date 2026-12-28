# Social activity feed

Canonical case study for a follow graph and hybrid chronological feed. Chapters: 42 primary, then 10, 16, 17, and 22. Labs L02, L10, and L11 are educational models. They do not prove this service's PostgreSQL inbox, Kafka fan-out, Redis first-page cache, or keyset cursor.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This module is chronological. It has no recommender and does not scrape other services.

## What it does

- `POST /api/v1/follows/{userId}` follows a user. Repeat follows are idempotent.
- `DELETE /api/v1/follows/{userId}` unfollows.
- `POST /api/v1/posts` creates a post. `Idempotency-Key` is required.
- `DELETE /api/v1/posts/{id}` deletes a post owned by the caller. A foreign or missing post returns `404`.
- `GET /api/v1/feed?cursor=&limit=` returns the caller's feed. The cursor encodes `createdAt` plus post id. It is a position, not an authorization claim.

Supporting routes: `POST/DELETE /api/v1/blocks/{userId}` and `POST /api/v1/me/visibility`.

Visibility policy:

- The feed shows posts from accounts the caller follows, plus the caller's own posts.
- A `PRIVATE` account is visible only to followers and the owner.
- A `FOLLOWERS` post is visible only to followers and the owner.
- A block in either direction hides posts.
- Delete, unfollow, block, and privacy are re-checked at read, including after a cache hit.

Post text is 1–500 characters. Page limit is 1–50, default 20.

Ordinary authors use fan-out-on-write. When follower count is at least `app.fanout.celebrity-threshold`, new posts use fan-out-on-read. The reader merges inbox rows with pulled celebrity posts, deduplicates by post id, and orders by `createdAt DESC, id DESC`.

Each account stores `feed_version`. The first-page Redis cache is keyed by user and accepted only when the version matches. Cache keys are bounded to one first page per user, with TTL. Redis failure falls back to PostgreSQL.

Fan-out writes inbox rows in bounded batches. Unique `(user_id, post_id)` makes a retry a no-op. Kafka delivery is at-least-once. The consumer inbox unique `event_id` ignores a replay.

`201` on create means the post and outbox row committed. The follower feed is eventually consistent until fan-out applies.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/social-activity-feed
export POSTGRES_HOST_PORT=5437
export REDIS_HOST_PORT=6380
export KAFKA_HOST_PORT=9094
docker compose up -d
export POSTGRES_PORT=5437
export POSTGRES_PASSWORD=feed-local-only
export REDIS_PORT=6380
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9094
export FEED_CLIENT_A_PASSWORD=replace-local-client-a
export FEED_CLIENT_B_PASSWORD=replace-local-client-b
export FEED_CLIENT_C_PASSWORD=replace-local-client-c
export FEED_CLIENT_D_PASSWORD=replace-local-client-d
export FEED_CELEBRITY_PASSWORD=replace-local-celebrity
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8087`. It refuses to start if a synthetic password is blank. Compose publishes PostgreSQL, Redis, and Kafka on loopback only. Host port 5432 was already in use on the verification machine, so the smoke used 5437.

Health: `GET /actuator/health`. Readiness checks the database. Redis is optional for readiness because the feed falls back to PostgreSQL.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u client-b:replace-local-client-b -X POST \
  http://127.0.0.1:8087/api/v1/follows/client-a

curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-post-a1' \
  -d '{"text":"hello feed"}' \
  http://127.0.0.1:8087/api/v1/posts

curl -sS -u client-b:replace-local-client-b \
  "http://127.0.0.1:8087/api/v1/feed?limit=20"
```

## Context

```mermaid
flowchart LR
  Client --> API[Feed API on loopback]
  API --> PG[(PostgreSQL)]
  API --> Redis[(Redis first page)]
  API --> Relay[Outbox relay]
  Relay --> Kafka[(Kafka)]
  Kafka --> Fanout[Fan-out worker]
  Fanout --> PG
```

## Post then read

```mermaid
sequenceDiagram
  participant A as Author
  participant API as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  participant F as Fan-out
  participant B as Follower
  A->>API: POST /api/v1/posts
  API->>P: insert post and outbox
  API-->>A: 201
  R->>K: publish post.created key=authorId
  K->>F: consume with inbox dedup
  F->>P: bounded inbox batches or mark PULL
  B->>API: GET /api/v1/feed
  API->>P: merge inbox and pull, authorize
  API-->>B: chronological page
```

## Event contract

Topic `feed.events`. Partition key is the author id. Schema version 1. Ordering is per author, not across the topic.

| Field | Meaning |
| --- | --- |
| `eventId` | Stable UUID generated with the outbox row |
| `eventType` | `post.created` or `post.deleted` |
| `eventVersion` | `1` |
| `occurredAt` | UTC instant |
| `correlationId` | Request correlation ID |
| `postId` | Post UUID |
| `authorId` | Synthetic author |
| `fanoutMode` | `PUSH` or `PULL` |

## Rebuild and outage

To rebuild the inbox projection, delete `feed_inbox` and `fanout_jobs`, insert `PENDING` jobs for non-deleted `PUSH` posts, and run the fan-out worker. `PULL` posts need no inbox rows.

If Kafka is down, creates still commit and follower feeds lag. If Redis is down, reads use PostgreSQL. If PostgreSQL is down, requests fail.

## Assumptions

These figures are hypothetical study assumptions. They are not measurements.

| Item | Assumption |
| --- | --- |
| Celebrity threshold | 8 followers in the default profile |
| Fan-out batch | 10 followers per job step |
| Cache | First page only, TTL 15 seconds |
| Local SLO | A loopback create completes against one local PostgreSQL. Fan-out is asynchronous |
| Cost | One local PostgreSQL, Redis, and Kafka. No cloud bill is estimated |

## Trade-offs

See [docs/adr-0001-hybrid-fanout.md](docs/adr-0001-hybrid-fanout.md).

## Limits

- One process and one of each dependency.
- Chronological only. No ranking model.
- No production guarantee.

## Failure drill

[docs/failure-drill.md](docs/failure-drill.md)

## Load script

[scripts/load-feed.sh](scripts/load-feed.sh) records a local elapsed time. It is not a capacity claim.

## Tests

```bash
./mvnw -f case-studies/social-activity-feed/pom.xml -B verify
./mvnw -f case-studies/social-activity-feed/pom.xml -B verify -Pintegration
```

Integration tests start PostgreSQL 18.7, Redis 8.10.5, and Kafka 4.4.0 with Testcontainers.
