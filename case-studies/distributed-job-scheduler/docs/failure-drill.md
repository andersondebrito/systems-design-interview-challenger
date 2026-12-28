# Failure drill — PostgreSQL unavailable during due work

- Date: 2026-12-28
- Module: `case-studies/distributed-job-scheduler`
- Status: PASS. The local Compose drill paused PostgreSQL. Readiness and create timed out. After unpause, a due synthetic report reached `SUCCEEDED`.

## Hypothesis

While PostgreSQL is paused, readiness fails and workers cannot claim. After the database returns, a due synthetic report reaches `SUCCEEDED` once.

## Setup

Local Compose PostgreSQL on `127.0.0.1:5435`. App on `127.0.0.1:8084` with `WORKER_ID=worker-1`. A second process ran on `127.0.0.1:8085` with `WORKER_ID=worker-2`. Synthetic clients only.

## Injection

Pause `distributed-job-scheduler-postgres-1` after both processes were healthy.

## Observation

- During the pause, `GET /actuator/health/readiness` timed out after 5 seconds with HTTP `000`.
- During the pause, `POST /api/v1/jobs` timed out after 4 seconds with HTTP `000`.
- After unpause, readiness returned `{"status":"UP"}`.
- Job `9201decb-aade-4300-a2f6-baa7f8786ff2` was created and run `ae27e8f4-c208-4be1-9eb7-c361c93baeb4` reached `SUCCEEDED`.
- Final backlog: jobs `COMPLETED` 3, runs `SUCCEEDED` 3, due jobs 0, claimable runs 0.

The first pause attempt left a readiness curl waiting without a timeout. That command was stopped, PostgreSQL was unpaused, and the drill was repeated with curl timeouts.

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Claims stop while the database is paused | Create timed out; no new job ID was returned |
| Readiness fails while the database is paused | Readiness timed out with HTTP `000` |
| A due run succeeds after the database returns | Run `ae27e8f4-c208-4be1-9eb7-c361c93baeb4` reached `SUCCEEDED` |

## Rollback

Unpause PostgreSQL. The worker poll claims remaining due runs.

## Clock assumption

Lease expiry uses the injected UTC clock. The drill did not change host time.
