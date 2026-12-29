# Failure drill — Kafka pause during checkout

1. Start Compose and the application from the README.
2. Create a checkout and confirm it reaches `COMPLETED`.
3. Pause Kafka: `docker compose pause kafka`.
4. Create a second checkout. The HTTP create should still return `201` and `NEW`, because the write and outbox commit in PostgreSQL.
5. `GET /api/v1/checkouts/{id}` should keep showing `NEW` or the last committed saga state. Readiness still checks the database, not Kafka.
6. Unpause Kafka. The relay republishes unpublished rows. The checkout should reach `COMPLETED` without a second capture.

Expected limit: a paused broker delays the saga. It does not invent a payment result.
