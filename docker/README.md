# Docker

Operational guide for local images and per-app Compose files. Chapters 31–36. This is not a production deployment guide.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

There is no global Compose stack. Start one application at a time. Keep published ports on `127.0.0.1`. Do not start the quarantined Spring recipe under `labs/legacy/examples/spring-recipe/`.

## Build context and non-root images

Each implemented module has its own `Dockerfile`. The build context is that module directory after the jar exists:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
./mvnw -f case-studies/url-shortener/pom.xml -B package
docker build -t url-shortener:local case-studies/url-shortener
docker image inspect url-shortener:local --format '{{.Id}} {{.RepoTags}} {{.Config.User}}'
```

Expected runtime user is `app`. The image pin is `eclipse-temurin:21.0.13.1_2-jre-noble`. Do not retag or run `latest`.

The 2026-12-29 audit did **not** build these images. Image build remains **NOT RUN** until a later local command records a digest.

Verify a built image before any local run:

```bash
docker image inspect url-shortener:local --format 'user={{.Config.User}}'
docker run --rm --user app url-shortener:local id
```

The process user must not be `root`.

## Isolation rules

- One Compose project name per app, for example `docker compose -p audit-url`.
- Publish dependency ports on loopback only. Every registered `compose.yml` already binds `127.0.0.1`.
- Host port 5432 may already be taken. Override `POSTGRES_HOST_PORT` and the matching application `POSTGRES_PORT`.
- Stop only the Compose project you started. Do not remove unrelated containers or volumes.
- Credentials come from the environment or the module `.env.example` synthetic values. Do not bake real secrets into an image.
- Application processes bind to `127.0.0.1` by default through `APP_BIND_ADDRESS`.

## Per-app Compose examples

Dependencies only. The Java process is started separately with Maven or a locally built image.

| Module | Compose | Default loopback ports |
| --- | --- | --- |
| URL shortener | [case-studies/url-shortener/compose.yml](../case-studies/url-shortener/compose.yml) | Postgres 5432, Redis 6379, app 8080 |
| Rate limiter | [case-studies/distributed-rate-limiter/compose.yml](../case-studies/distributed-rate-limiter/compose.yml) | Redis 6379, app 8081 |
| Reservations | [case-studies/appointment-reservations/compose.yml](../case-studies/appointment-reservations/compose.yml) | Postgres 5432, Kafka 9092, app 8082 |
| Event ingestion | [case-studies/event-ingestion-analytics/compose.yml](../case-studies/event-ingestion-analytics/compose.yml) | Postgres 5432, Kafka 9092, app 8095 |

Other implemented modules follow the same pattern. See each module README.

Example, URL shortener, with occupied default ports:

```bash
cd case-studies/url-shortener
POSTGRES_HOST_PORT=5450 REDIS_HOST_PORT=6380 docker compose -p local-url up -d
export POSTGRES_PORT=5450 REDIS_PORT=6380
export POSTGRES_PASSWORD=url-shortener-local-only
export URL_SHORTENER_OWNER_A_PASSWORD=replace-local-owner-a
export URL_SHORTENER_OWNER_B_PASSWORD=replace-local-owner-b
../../mvnw -f pom.xml -B spring-boot:run
```

Cleanup for that project only:

```bash
docker compose -p local-url down
```

## Image and dependency pins

Pins live in [docs/adrs/0001-toolchain.md](../docs/adrs/0001-toolchain.md):

- `eclipse-temurin:21.0.13.1_2-jre-noble`
- `postgres:18.7`
- `redis:8.10.5`
- `apache/kafka:4.4.0`
- `opensearchproject/opensearch:3.10.1`
- `pgvector/pgvector:1.0.0-pg18`

Confirm a pulled tag before use:

```bash
docker image inspect postgres:18.7 --format '{{.RepoTags}} {{.Id}}'
```

## Failure and cleanup

If a Compose health check stays unhealthy, read `docker compose -p <project> logs` and stop that project. Do not prune the engine. Disk on the audit machine was 93% full; leftover Testcontainers images are a local risk.

## Status

- Per-app Compose files: present and loopback-bound
- Selected Compose smokes on 2026-12-29: URL shortener, rate limiter, reservations, ingestion
- Module image builds: **NOT RUN**
- External CI: **NOT RUN**
