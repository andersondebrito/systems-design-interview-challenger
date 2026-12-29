# Evidence — Video delivery

- Date: 2026-12-29
- Operator: local agent run
- Git revision: working tree on `484d853`, not committed
- Scope: `case-studies/video-delivery`

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java: OpenJDK 21.0.4, Homebrew
- Maven: Wrapper 3.4.0, Apache Maven 3.10.3
- Docker: 24.0.2
- Images: `postgres:18.7`, `pgsty/silo:RELEASE.2026-12-16T00-00-00Z`
- Spring Boot: 4.2.1
- AWS SDK S3: 2.61.7
- Testcontainers MinIO: 2.0.5
- FFmpeg: not installed. Actual transcoding NOT RUN

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `./mvnw -f case-studies/video-delivery/pom.xml -B verify` first passing unit run | 0 | PASS, 9 tests. Finished 2026-12-29T14:02:46Z |
| `./mvnw -f case-studies/video-delivery/pom.xml -B verify -Pintegration` first run | 1 | FAIL. Testcontainers rejected `pgsty/silo` until `asCompatibleSubstituteFor("minio/minio")` |
| `./mvnw -f case-studies/video-delivery/pom.xml -B verify -Pintegration` second run | 1 | FAIL. Health indicator bean name collided with `objectStore` |
| `./mvnw -f case-studies/video-delivery/pom.xml -B verify -Pintegration` after those fixes | 0 | PASS, Surefire 9, Failsafe 5. Finished 2026-12-29T14:03:58Z |
| Local Compose smoke on `127.0.0.1:8089` | 0 | PASS |
| Silo pause drill, first run | 1 | Readiness hung because the S3 client had no short timeout. Playback URL issue still returned 200 because signing is local |
| Silo pause drill after 1 s connect and 2 s socket timeouts | 0 | PASS |
| `scripts/load-video.sh` | 0 | `measured_local_elapsed_seconds=1.837`, 5 creates |
| `./mvnw -f case-studies/video-delivery/pom.xml -B verify -Pintegration` after the timeout fix | 0 | PASS, Surefire 9, Failsafe 5. Finished 2026-12-29T14:07:06Z |
| `./mvnw -f case-studies/video-delivery/pom.xml -B clean verify` | 0 | PASS, 9 tests. Finished 2026-12-29T14:07:21Z |
| `./mvnw -f case-studies/video-delivery/pom.xml -B verify -Pintegration` after clean | 0 | PASS, Surefire 9, Failsafe 5. Finished 2026-12-29T14:07:51Z |
| `./mvnw -B verify` after registering the module | 0 | PASS, reactor unit suite including video delivery 9. Finished 2026-12-29T14:09:08Z |
| Dockerfile image build |  | NOT RUN |
| Actual FFmpeg transcoding |  | NOT RUN |
| `./mvnw -f case-studies/video-delivery/pom.xml -B -Pjava25-compat verify` |  | NOT RUN |
| External GitHub Actions |  | NOT RUN |

Host port 5432 was occupied by unrelated `reprise-postgres`. The smoke used `POSTGRES_HOST_PORT=5439` and `S3_HOST_PORT=9000`.

The first Compose healthcheck used `silo healthcheck live http://127.0.0.1:9000`, which Silo rejected as too many arguments. The healthcheck was changed to `silo healthcheck`.

## Test summary

Unit and slice, Surefire:

- `VideoApiWebTest`: 5
- `DomainRulesTest`: 4
- Total: 9, failures 0, errors 0, skipped 0

Integration, Failsafe:

- `VideoDeliveryIT`: 5
- Total: 5, failures 0, errors 0, skipped 0
- `failsafe-summary.xml`: completed 5

Categories:

- Negative: missing object, wrong MP4 header, oversize object, unauthenticated playback, foreign owner
- Concurrent: two creates keep distinct assets
- Retry: simulated transcoder failure then successful retry
- Isolation: owner-b cannot read or play owner-a assets
- Idempotency: repeated create and repeated complete
- Expiry: playback URL rejected after the 2 second test TTL
- Deletion: metadata hidden and object download fails after delete
- Duplicate processing: second simulated transcode does not create a second processed job

## Coverage

Unit-only after clean `jacoco.exec` at 2026-12-29T14:07:21Z:

- Domain lines 79/95 = 83.2%
- Domain branches 44/68 = 64.7%
- Module lines 156/701 = 22.3%
- Module branches 78/227 = 34.4%

After the passing integration run at 2026-12-29T14:07:51Z:

- Domain lines 83/95 = 87.4%
- Domain branches 47/68 = 69.1%
- Module lines 594/701 = 84.7%
- Module branches 131/227 = 57.7%

The JaCoCo check is 80% line coverage on `io.github.systemsdesignchallenger.*.domain`. Branch coverage is reported and is not the gate.

## Smoke

- Health and readiness `UP` on 8089
- Unauthenticated playback returned 401
- Create `smoke-clip-1` returned id `74a51d02-5f99-41f4-bae3-8543e5538b98`
- Retry returned the same id
- PUT of 71 synthetic bytes returned 200
- Complete returned `PROCESSING`, then `READY` with transcoder `simulated`
- `owner-b` received 404 for that asset
- Playback download returned 200 and 71 bytes
- Diagnostics: unpublished 0, ready 1, objectStoreAvailable true, transcoder simulated
- Application logs did not contain signed URLs

Silo pause drill, final run:

- Asset `5a1a7a75-12b9-4363-b356-5758d80834b0` was `READY`
- Metadata GET during the pause returned 200
- Playback URL issue returned 200 in 0.126 s
- Object download timed out
- Readiness returned 503 `DOWN` in 6.173 s
- After unpause, download returned 200 with 71 bytes and readiness returned `UP`

Load script:

- `measured_local_elapsed_seconds=1.837`
- These figures are local elapsed times only. They are not a capacity claim

## Status

- Overall: PASS for local unit, integration, and smoke
- Blockers: none for those commands after the Silo substitute, bean-name, healthcheck, and timeout fixes
- Local-only limitations: Java 21.0.4 is older than the Temurin 21.0.13.1 image pin. External CI was not triggered. Java 25 was not run for this module. The Dockerfile was not built. FFmpeg was not installed. One PostgreSQL, one Silo node, and one local process were used. The dummy object is synthetic bytes, not a measured video encode. No bandwidth, CDN, or adaptive-bitrate test was run. Playback signing can succeed while the store is paused because the signature is computed locally.
- Reproducible commands: the two Maven commands in the module README, then the README startup and curl examples
