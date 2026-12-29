# Ride dispatch

Canonical case study for a fictional ride dispatch simulation. Chapters: 50 primary, then 10, 12, 17, and 32. Labs L05, L08, and L12 are educational models. They do not prove this service's offer fencing, search bulkhead, location sequence checks, PostgreSQL assignment, or Redis geospatial index.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a local study module. Coordinates, riders, and drivers are synthetic. There is no map, billing, real location tracking, or external ride API.

## What it does

- `POST /api/v1/drivers/me/location` records a driver coordinate. Sequence must increase. A stale or duplicate update returns `200` with `accepted: false`.
- `POST /rides` creates a synthetic pickup. `Idempotency-Key` is required. The service offers the nearest fresh available driver inside the radius.
- `GET /rides/{id}` returns the ride to the owning rider, the offered or assigned driver, or the operator. Anyone else receives `404`. The body does not include precise driver coordinates.
- `POST /rides/{id}/accept` assigns the offered driver. An expired offer returns `409`.
- `POST /rides/{id}/cancel` cancels a non-terminal ride for the rider or the offered or assigned driver.
- `POST /rides/{id}/complete` completes an assigned ride.
- `GET /api/v1/drivers/me/offers` returns only the caller's live offer.
- Operator routes: `POST /api/v1/ops/cleanup`, `POST /api/v1/ops/rebuild-index`, `GET /api/v1/ops/diagnostics`.

States: `REQUESTED`, `OFFERED`, `ASSIGNED`, `COMPLETED`, `CANCELLED`, `EXPIRED`. Allowed transitions are `REQUESTED→OFFERED|CANCELLED|EXPIRED`, `OFFERED→ASSIGNED|REQUESTED|CANCELLED|EXPIRED`, and `ASSIGNED→COMPLETED|CANCELLED`.

Users: `rider-a`, `rider-b`, `driver-a`, `driver-b`, `driver-c`, `operator`.

Coordinates must lie in the synthetic study region `|lat| ≤ 1` and `|lon| ≤ 1`. Distance uses a deterministic Haversine with Earth radius 6,371,000 m. The default radius is 2,000 m with a 0.5 m boundary tolerance. Candidates rank by distance, then driver id.

PostgreSQL is the assignment truth. Unique partial indexes allow one `OFFERED` ride and one `ASSIGNED` ride per driver. Offer generation is the fence token. Redis GEO is a derived availability index. Location TTL is 30 seconds. Offer TTL is 15 seconds. Request TTL is 60 seconds. The injected `Clock` decides expiry.

If Redis is unavailable, nearby search uses a bounded SQL scan of fresh `driver_locations` rows. Rebuild copies fresh `AVAILABLE` SQL locations back into Redis. See [docs/adr-0001-sql-truth-redis-geo.md](docs/adr-0001-sql-truth-redis-geo.md).

Race notes:

- Two ride creates can both see the same nearby driver. Driver row locks and the unique offer index keep one offer.
- Redis can lag SQL after a location write or an offer. Search re-checks SQL status, TTL, and Haversine radius before offering.
- An expired offer can still be `OFFERED` until cleanup. Accept checks the lease against the injected clock and denies it.

This module has no Kafka topic. The HTTP API is the contract.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/ride-dispatch
export POSTGRES_HOST_PORT=5444
export REDIS_HOST_PORT=6380
docker compose up -d
export POSTGRES_PORT=5444
export POSTGRES_PASSWORD=dispatch-local-only
export REDIS_PORT=6380
export DISPATCH_RIDER_A_PASSWORD=replace-local-rider-a
export DISPATCH_RIDER_B_PASSWORD=replace-local-rider-b
export DISPATCH_DRIVER_A_PASSWORD=replace-local-driver-a
export DISPATCH_DRIVER_B_PASSWORD=replace-local-driver-b
export DISPATCH_DRIVER_C_PASSWORD=replace-local-driver-c
export DISPATCH_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8094`. It refuses to start if a synthetic password is blank. Host port 5432 was already in use on the verification machine, so the smoke uses 5444. Redis smoke uses 6380.

Health: `GET /actuator/health`. Readiness checks the database. Redis is optional for readiness because nearby search can fall back to PostgreSQL.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u driver-a:replace-local-driver-a \
  -H 'Content-Type: application/json' \
  -d '{"latitude":0.0,"longitude":0.0,"sequence":1,"recordedAt":"2026-12-29T18:00:00Z"}' \
  http://127.0.0.1:8094/api/v1/drivers/me/location

curl -sS -u rider-a:replace-local-rider-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-ride-1' \
  -d '{"pickupLatitude":0.0,"pickupLongitude":0.0}' \
  http://127.0.0.1:8094/api/v1/rides

curl -sS -u driver-a:replace-local-driver-a \
  -H 'Idempotency-Key: smoke-accept-1' \
  -X POST \
  http://127.0.0.1:8094/api/v1/rides/{rideId}/accept
```

A second rider must not read the first rider's ride:

```bash
curl -sS -u rider-b:replace-local-rider-b \
  http://127.0.0.1:8094/api/v1/rides/{rideId}
```

Use a current UTC `recordedAt`. A timestamp more than 5 seconds in the future is rejected.

## Failure drill

Stop Redis after Compose is healthy. Create still offers a nearby driver from the bounded SQL fallback. Rebuild then returns `503`. See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f case-studies/ride-dispatch/pom.xml -B verify
./mvnw -f case-studies/ride-dispatch/pom.xml -B verify -Pintegration
```

Integration tests start real PostgreSQL 18.7 and Redis 8.10.5 containers. They do not mock the database or the geo index.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 20 location updates per second at peak
- ride create p99 under 200 ms on one local process
- one PostgreSQL, one Redis, one application process
- three synthetic drivers, radius 2,000 m

Limits:

- Synthetic coordinates in a 1-degree study box. No maps or live GPS.
- Redis GEO is derived. SQL remains assignment truth.
- SQL fallback scans at most 50 fresh locations.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Rider -->|HTTP basic| API[Dispatch API]
  Driver -->|HTTP basic| API
  Operator -->|HTTP basic| API
  API --> PG[(PostgreSQL assignment truth)]
  API --> Redis[(Redis GEO availability)]
```

```mermaid
sequenceDiagram
  participant Driver
  participant Rider
  participant API
  participant PG as PostgreSQL
  participant R as Redis GEO
  Driver->>API: POST /api/v1/drivers/me/location
  API->>PG: accept sequence and store location
  API->>R: GEOADD if AVAILABLE and fresh
  Rider->>API: POST /api/v1/rides
  API->>R: GEOSEARCH radius
  API->>PG: lock driver, offer, unique indexes
  API-->>Rider: 201 OFFERED
  Driver->>API: POST /rides/{id}/accept
  API->>PG: lease check and assign
  API-->>Driver: 200 ASSIGNED
```

## Load script

[scripts/load-dispatch.sh](scripts/load-dispatch.sh) records a local elapsed time. It is not a capacity claim.
