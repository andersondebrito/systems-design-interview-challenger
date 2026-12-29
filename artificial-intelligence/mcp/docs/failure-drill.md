# Failure drill — MCP agent

Local study drill. No production guarantee.

## PostgreSQL unavailable

1. Start Compose and the HTTP application as in the README.
2. Confirm `GET /api/v1/tickets` returns the synthetic tickets.
3. Stop PostgreSQL: `docker compose stop postgres`.
4. Repeat the list or an agent run. The API must return HTTP 503 Problem Details, not a 500 with a stack trace.
5. `GET /actuator/health` must report that the service is not ready.
6. Start PostgreSQL again and confirm the list recovers.

## Approval and replay

These paths are covered by `McpIT` and `TicketPolicyTest`. Apply without approval is denied. A reused approval is denied. Argument tampering is denied.

## Protocol versus policy

`McpProtocolIT` launches the packaged jar over stdio with the official SDK client. A passing policy test is not a protocol conformance claim. The official MCP conformance suite is NOT RUN.
