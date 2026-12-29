# Failure drill — Kafka pause during payment create

1. Start Compose and the application from the README.
2. Create a payment and confirm it reaches `AUTHORIZED`.
3. Pause Kafka: `docker compose pause kafka`.
4. Create a second payment. The HTTP create should still return `201` and `AUTHORIZED`, because the write and outbox commit in PostgreSQL.
5. `GET /api/v1/payments/{id}` should keep showing `AUTHORIZED`. Readiness still checks the database, not Kafka.
6. Unpause Kafka. The relay republishes unpublished rows. The inbox records the event IDs without a second provider effect.

Expected limit: a paused broker delays event delivery. It does not invent a provider result.
