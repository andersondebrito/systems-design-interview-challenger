# Failure drill — object store unavailable after upload

- Date: 2026-12-29
- Module: `case-studies/video-delivery`
- Status: PASS. The local Compose drill paused Silo after asset `5a1a7a75-12b9-4363-b356-5758d80834b0` was `READY`. Metadata stayed readable. Playback URL issue still returned 200 because signing is local. The object download timed out. Readiness returned 503. After unpause, playback download and readiness recovered.

## Hypothesis

Metadata already stored in PostgreSQL remains readable while Silo is paused. Operations that need the object store fail or time out. After Silo returns, playback works again.

## Setup

Local Compose PostgreSQL on `127.0.0.1:5439` and Silo on `127.0.0.1:9000`. Synthetic owners only. The S3 client uses a 1 second connect timeout and a 2 second socket timeout.

The first pause attempt left readiness hanging because the default S3 client had no short timeout. The client timeouts were then set, the process was restarted, and the later drill passed.

## Injection

Pause `video-delivery-silo-1` after the asset was `READY`.

## Observation

Final drill after the timeout fix:

- metadata `GET` returned 200 and `READY`
- playback URL issue returned 200 in 0.126 s because the signature is computed locally
- object download through the signed URL timed out after 5 s
- readiness returned 503 `DOWN` in 6.173 s
- after unpause, playback download returned 200 with 71 bytes and readiness returned `UP`

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Metadata remains readable | `GET` returned 200 and `READY` |
| Object download fails while Silo is paused | curl timed out |
| Readiness reports the store down | 503 `DOWN` |
| Repair restores download | 200 and 71 bytes |

## Rollback

Unpause Silo. Confirm readiness and playback.
