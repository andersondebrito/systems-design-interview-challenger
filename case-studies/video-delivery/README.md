# Video delivery

Canonical case study for a synthetic video asset control plane. Chapters: 44 primary, then 4, 18, and 32. Labs L08 and L09 are educational models. They do not prove this service's PostgreSQL metadata, transactional outbox, or signed object-store URLs.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a metadata and signed-URL MVP. It is not a streaming platform. Bytes stay in a private local S3-compatible store. Playback uses a short-lived signed GET URL. The transcoder in this module is simulated and labeled `simulated`. Actual FFmpeg was **NOT RUN**.

## What it does

- `POST /api/v1/assets` creates an upload session. `Idempotency-Key` is required. The server chooses the object key. The client cannot pick a storage path.
- The response includes a short-lived presigned PUT URL.
- `POST /api/v1/assets/{id}/complete` checks that the object exists at the session key, that size matches the declared size and the 1 MiB bound, that the type is `video/mp4`, and that the object starts with an MP4 `ftyp` box.
- `GET /api/v1/assets/{id}` returns metadata for the owner.
- `GET /api/v1/assets/{id}/playback` returns a signed GET URL scoped to that asset and TTL. Only a `READY` asset owned by the caller can play.
- `DELETE /api/v1/assets/{id}` marks the asset `DELETED` and removes the source and manifest objects.

Supporting operator routes: `GET /api/v1/ops/diagnostics` and `POST /api/v1/ops/assets/{id}/retry`.

Statuses: `PENDING_UPLOAD`, `PROCESSING`, `READY`, `FAILED`, `DELETED`.

The owner comes from the authenticated principal. A foreign or deleted asset returns `404`. Unauthenticated playback returns `401`.

Complete writes `PROCESSING` and an outbox row in one transaction. The relay runs a simulated transcoder that writes a mock manifest labeled `simulated`. Duplicate processing is ignored through `processed_jobs`. A failed attempt stays `PROCESSING` until 3 attempts, then `FAILED`. Retry is safe because the job is keyed by asset id and version.

Upload session TTL is 10 minutes. Presigned PUT TTL is 5 minutes. Playback TTL is 60 seconds in the default profile. Logs record asset id and status. They do not record signed URLs or signing material.

The bucket is private. Compose binds PostgreSQL and Silo to loopback. Official MinIO community images were not anonymously pullable on 2026-12-29, so the local store is the pinned Silo fork `pgsty/silo:RELEASE.2026-12-16T00-00-00Z`.

CDN, HLS adaptive bitrate, origin protection, retention, and lifecycle rules are design proposals only. See [docs/adr-0001-signed-urls-versus-public-origin.md](docs/adr-0001-signed-urls-versus-public-origin.md).

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/video-delivery
export POSTGRES_HOST_PORT=5439
export S3_HOST_PORT=9000
docker compose up -d
export POSTGRES_PORT=5439
export POSTGRES_PASSWORD=video-local-only
export S3_ENDPOINT=http://127.0.0.1:9000
export S3_ACCESS_KEY=video
export S3_SECRET_KEY=video-local-only-secret
export VIDEO_OWNER_A_PASSWORD=replace-local-owner-a
export VIDEO_OWNER_B_PASSWORD=replace-local-owner-b
export VIDEO_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8089`. It refuses to start if a synthetic password or S3 secret is blank. Host port 5432 was already in use on the verification machine, so the smoke used 5439.

Health: `GET /actuator/health`. Readiness checks the database and the object store.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

Generate dummy media. This is original synthetic bytes, not footage:

```bash
python3 - <<'PY'
from pathlib import Path
payload = b"SYNTHETIC-TEST-MEDIA-NO-COPYRIGHTED-FOOTAGE"
ftyp = bytes.fromhex("000000186674797069736f6d0000000069736f6d")
mdat = (8 + len(payload)).to_bytes(4, "big") + b"mdat" + payload
Path("/tmp/synthetic-clip.mp4").write_bytes(ftyp + mdat)
print(len(ftyp + mdat))
PY
```

```bash
SIZE=$(wc -c < /tmp/synthetic-clip.mp4 | tr -d ' ')
SESSION=$(curl -sS -u owner-a:replace-local-owner-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-clip-1' \
  -d "{\"title\":\"synthetic clip\",\"contentType\":\"video/mp4\",\"sizeBytes\":$SIZE}" \
  http://127.0.0.1:8089/api/v1/assets)
echo "$SESSION"
```

Upload with the returned `uploadUrl`, then complete, wait for `READY`, and request playback. Do not paste signed URLs into logs.

## Failure drill

Pause Silo after a completed upload. Complete or playback should fail with `503` if the object store is required. Metadata already stored in PostgreSQL remains readable. See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f case-studies/video-delivery/pom.xml -B verify
./mvnw -f case-studies/video-delivery/pom.xml -B verify -Pintegration
```

Integration tests start real PostgreSQL 18.7 and Silo containers. They do not mock the database or the object store.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 20 upload-session creates per second at peak
- metadata read p99 under 200 ms on one local process
- playback URL issue p99 under 300 ms
- one PostgreSQL, one object-store node, one application process

Limits:

- Simulated transcoder only. No HLS ladder, no CDN, no bandwidth test.
- Dummy media is a tiny synthetic MP4-like object, not a playable production encode.
- One local bucket, no lifecycle job beyond delete cleanup.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Client -->|HTTP basic| API[Video API]
  API --> PG[(PostgreSQL metadata and outbox)]
  API -->|presign| Silo[(Private Silo bucket)]
  Client -->|presigned PUT/GET| Silo
  Relay[Outbox relay] --> PG
  Relay --> Transcoder[Simulated transcoder]
  Transcoder --> Silo
```

```mermaid
sequenceDiagram
  participant Owner
  participant API
  participant PG as PostgreSQL
  participant Store as Silo
  Owner->>API: POST /api/v1/assets
  API->>PG: insert PENDING_UPLOAD
  API-->>Owner: presigned PUT
  Owner->>Store: PUT synthetic object
  Owner->>API: POST /complete
  API->>Store: HEAD and prefix check
  API->>PG: PROCESSING plus outbox
  API->>Store: simulated manifest
  API->>PG: READY
  Owner->>API: GET /playback
  API-->>Owner: signed GET with TTL
```
