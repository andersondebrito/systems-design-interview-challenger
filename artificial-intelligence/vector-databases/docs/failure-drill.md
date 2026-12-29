# Failure drill — missing or stopped pgvector

This drill is local only. It does not claim production recovery.

## Stop PostgreSQL

1. Start Compose and the application as described in the README.
2. Confirm `GET /actuator/health` is `UP`.
3. Run `docker compose stop postgres`.
4. `POST /api/v1/retrieval/query` should return `503` with Problem Details. Readiness should leave `UP` because the database check fails.
5. Start PostgreSQL again with `docker compose start postgres`.
6. After the database is healthy, query again.

## Start against PostgreSQL without pgvector

1. Stop the module Compose project.
2. Start a plain `postgres:18.7` container on the same local port, without the `vector` extension.
3. Start the application.
4. Flyway `CREATE EXTENSION vector` or the startup extension check must fail clearly. The process must not serve retrieval.

Restore the pinned `pgvector/pgvector:1.0.0-pg18` image before further study.
