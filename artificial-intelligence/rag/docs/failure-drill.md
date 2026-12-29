# Failure drill — RAG

Local study drill. No production guarantee.

## PostgreSQL unavailable

1. Start Compose and the application as in the README.
2. Confirm `POST /api/v1/ask` returns a grounded or abstained JSON body.
3. Stop PostgreSQL: `docker compose stop postgres`.
4. Repeat the ask. The API must return HTTP 503 Problem Details, not a 500 with a stack trace.
5. `GET /actuator/health` must report that the service is not ready.
6. Start PostgreSQL again and confirm ask recovers.

## Missing pgvector

1. Start a plain PostgreSQL image without the `vector` extension.
2. Start the application against that database.
3. Startup or Flyway must fail clearly because `CREATE EXTENSION vector` is unavailable.
4. Do not treat a missing extension as an empty knowledge base.

## Provider timeout and budget

These paths are covered by `RagTimeoutIT` and `RagBudgetIT`. The timeout fixture returns immediately and does not sleep. A context larger than `app.provider.max-context-chars` abstains with reason `budget`.
