# Failure drill — Kafka unavailable after create

- Date: 2026-12-28
- Module: `case-studies/social-activity-feed`
- Status: PASS. The local Compose drill paused Kafka, create still returned 201, one unpublished outbox row remained, the follower feed lagged, and after unpause the unpublished count became 0 and the follower feed showed the paused post.

## Hypothesis

Create still returns `201` while Kafka is paused. The outbox keeps unpublished rows. The follower feed does not yet show the post. After Kafka returns, fan-out applies and the follower feed shows the post.

## Setup

Local Compose PostgreSQL on `127.0.0.1:5437`, Redis on `127.0.0.1:6380`, and Kafka on `127.0.0.1:9094`. Synthetic clients only. `client-b` followed `client-a`.

## Injection

Pause `social-activity-feed-kafka-1` after the service was healthy.

## Observation

- create of `smoke-post-pause-2` returned 201, id `6ad5449f-1680-4f29-9faa-b96dbf8739e8`
- unpublished outbox count was 1
- follower feed during the pause still showed the earlier post `b6f27ae9-2b18-4eb4-8681-40ca4d65dc00` and did not show the paused post
- after unpause, unpublished count became 0
- the first follower read after unpause was a cache hit of version 25 without the paused post
- the next uncached follower read showed the paused post at version 26

## Expected versus actual

| Expectation | Actual |
| --- | --- |
| Create succeeds without Kafka | Local Compose drill returned 201 |
| Outbox remains unpublished during the pause | Unpublished count was 1 |
| Follower feed lags during the pause | Paused post was absent |
| Feed recovers after Kafka returns | Unpublished count became 0 and the paused post appeared |

## Rollback

Unpause Kafka. The scheduled relay publishes remaining rows and the fan-out worker drains jobs.

## Evidence

[docs/evidence/2026-12-28-social-activity-feed.md](../../../docs/evidence/2026-12-28-social-activity-feed.md)
