# ADR 0001 — Signed URLs versus a public origin

- Status: accepted for the local study module
- Date: 2026-12-29

## Context

A video control plane has to accept uploads, keep metadata, and let an authorized viewer fetch bytes. A public bucket or a long-lived credential would make every object readable by anyone who learns the URL. A CDN and HLS ladder are common production answers, but this module is a local MVP with synthetic media.

## Decision

- Store metadata, idempotency, outbox, and processed jobs in PostgreSQL.
- Store bytes in a private S3-compatible bucket on loopback.
- Issue short-lived presigned PUT and GET URLs. Scope playback to one asset and a TTL.
- Choose the object key on the server. Reject a missing, wrong-sized, oversized, or non-MP4 object at complete.
- Run a simulated transcoder that writes a mock manifest labeled `simulated`.
- Keep CDN, HLS adaptive bitrate, origin protection, retention, and lifecycle as design proposals.

## Consequences

- Complete returns `PROCESSING`. Playback waits until the simulated job marks `READY`.
- A leaked playback URL works only until the TTL.
- Object-store downtime returns `503` on operations that need the store.
- No claim is made about bandwidth, startup time, or adaptive bitrate.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| Public bucket | Anyone with the object URL could read the bytes |
| Application-proxied download | The API would carry every byte and hide the signed-URL design |
| Real FFmpeg ladder | FFmpeg was not installed, and the prompt allows a labeled simulated transcoder |
| Official MinIO image | Community MinIO images were not anonymously pullable on 2026-12-29 |

## Design proposals, not implemented

- Put a CDN in front of the origin and keep origin access private.
- Package HLS renditions and document that this MVP does not measure adaptive playback.
- Add retention and lifecycle rules that delete `DELETED` objects after a grace period.
