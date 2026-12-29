# Failure drill — PostgreSQL pause during a journal post

1. Start Compose and the application from the README.
2. Fund `cash-a` from `equity-a` and confirm the balance.
3. Pause PostgreSQL: `docker compose pause postgres`.
4. `GET /actuator/health/readiness` should leave `UP`.
5. `POST /api/v1/journals` should fail. The service must not invent a posted journal.
6. Unpause PostgreSQL. Readiness should return to `UP`.
7. A new journal post with a fresh idempotency key and source id should succeed.

Expected limit: a paused database stops writes. It does not create a partial journal.
