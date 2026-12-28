# URL shortener

Canonical case study for a single Spring Boot service. Chapters: 37 primary, then 5, 10, and 17. Labs L02 and L11 are educational models only. They do not prove this service's cache or pagination behavior.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

## What it does

- `POST /api/v1/links` creates a short code for an `http` or `https` destination. An optional alias is unique across owners.
- `GET /r/{code}` returns `302` with `Cache-Control: private, no-store`. Missing codes return `404`. Expired or retired codes return `410`.
- `GET /api/v1/links` lists the authenticated owner's links with keyset pagination.
- `PUT /api/v1/links/{code}` replaces the destination when `If-Match` carries the current version.
- `DELETE /api/v1/links/{code}` retires the link and deletes the Redis key.

The service does not fetch or unfurl the destination. It is an authenticated open redirector. Do not publish it on a trusted public host without an abuse review. Creation is rate-limited per process. Logs record the code, owner, and destination host. They do not record the full destination.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/url-shortener
docker compose up -d
export POSTGRES_PASSWORD=url-shortener-local-only
export URL_SHORTENER_OWNER_A_PASSWORD=replace-local-owner-a
export URL_SHORTENER_OWNER_B_PASSWORD=replace-local-owner-b
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8080`. It refuses to start if an owner password is blank. Compose publishes PostgreSQL and Redis on loopback only. If host port 5432 is already taken, set `POSTGRES_HOST_PORT` and `POSTGRES_PORT` to a free port.

Health: `GET /actuator/health`. Readiness checks the database. Redis health is visible and is not required for readiness, because redirects fall back to PostgreSQL.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u owner-a:replace-local-owner-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: create-docs-1' \
  -d '{"destination":"https://example.com/docs","alias":"docs"}' \
  http://127.0.0.1:8080/api/v1/links

curl -sSI http://127.0.0.1:8080/r/docs

curl -sS -u owner-a:replace-local-owner-a \
  'http://127.0.0.1:8080/api/v1/links?limit=20'

curl -sS -u owner-a:replace-local-owner-a -X DELETE \
  http://127.0.0.1:8080/api/v1/links/docs
```

`X-Redirect-Source` is `cache` or `database`.

## Context

```mermaid
flowchart LR
  Client --> API[URL shortener on loopback]
  API --> PG[(PostgreSQL)]
  API --> Redis[(Redis cache)]
```

## Create and redirect

```mermaid
sequenceDiagram
  participant C as Client
  participant A as API
  participant P as PostgreSQL
  participant R as Redis
  C->>A: POST /api/v1/links
  A->>P: insert unique code
  A->>R: delete negative cache key
  A-->>C: 201 code and expiry
  C->>A: GET /r/code
  A->>R: read-through lookup
  alt cache miss
    A->>P: load link
    A->>R: store with TTL
  end
  A-->>C: 302 Location
```

## Assumptions

These figures are hypothetical study assumptions. They are not measurements.

| Item | Assumption |
| --- | --- |
| Create rate | 20 requests per owner burst, refill 2 per second, process-local |
| Redirect mix | Mostly reads of existing codes |
| Local SLO | A loopback redirect completes without a public availability target |
| Cost | One local PostgreSQL and one local Redis. No cloud bill is estimated |
| Cache stale window | At most 30 seconds if invalidation fails |
| Negative cache | 2 seconds |

## Trade-offs

See [docs/adr-0001-ids-and-redirects.md](docs/adr-0001-ids-and-redirects.md). Random codes versus deterministic IDs, and 302 with `no-store` versus a cacheable 301, are the recorded decisions. Sharding and CDN placement are design notes only.

## Limits

- One process. The rate limiter is not shared across instances.
- Redis is a cache. PostgreSQL owns the link.
- No click analytics, custom domains, or malware scanning.
- No production guarantee.

## Failure drill

[docs/failure-drill.md](docs/failure-drill.md)

## Load script

[perf/k6-create-read.js](perf/k6-create-read.js) is illustrative. It has not been run unless the evidence file says otherwise. Do not treat it as a capacity result.

## Tests

```bash
./mvnw -f case-studies/url-shortener/pom.xml -B verify
./mvnw -f case-studies/url-shortener/pom.xml -B verify -Pintegration
```

Integration tests start PostgreSQL 18.7 and Redis 8.10.5 with Testcontainers.
