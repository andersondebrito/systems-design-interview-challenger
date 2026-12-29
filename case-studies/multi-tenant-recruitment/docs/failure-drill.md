# Failure drill — Kafka pause during job create

1. Start Compose and the application from the README.
2. Create a job as `recruiter-north` and confirm `201`.
3. Pause Kafka: `docker compose pause kafka`.
4. Create another job with a fresh idempotency key. The HTTP create should still succeed and leave an unpublished outbox row.
5. Unpause Kafka. The relay should publish the pending row.
6. Readiness should stay `UP` while PostgreSQL is healthy. A paused database is a separate drill: writes fail and readiness leaves `UP`.

Expected limit: a paused broker delays notification. It does not roll back a committed job.
