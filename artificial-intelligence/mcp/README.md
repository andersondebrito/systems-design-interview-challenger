# MCP agent

Canonical AI module for an educational agent and a local Model Context Protocol server. Chapters: 61 primary, then 33 and 35. Lab L14 is an educational in-process approval gate for amount, expiry, tenant, and replay. It does not prove this service.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a local study module. Tickets, tenants, and users are synthetic. The default planner is `fake-deterministic`. No real LLM is required. The MCP server uses the official Java SDK `io.modelcontextprotocol.sdk:mcp` 2.2.1 and the stdio transport from protocol 2025-11-25. HTTP routes under `/api/v1` are the agent API. They are not MCP endpoints.

## What it does

- `GET /api/v1/tickets` lists synthetic tickets authorized for the authenticated principal and tenant.
- `POST /api/v1/agent/runs` validates the prompt, allowlist, and tool budget, then runs one fake-planned tool. A status change returns the proposed arguments and does not mutate the ticket.
- `POST /api/v1/approvals` records an independent approval bound to the exact apply tool name, normalized argument hash, authenticated principal, expiry, and single-use action id. Admin or owner only.
- `POST /api/v1/actions/{id}/apply` applies the change only when that approval matches. Replay, expiry, argument tampering, and stale versions fail closed.
- `GET /api/v1/audit` returns recent audit events for the authenticated tenant.
- Operator route: `GET /api/v1/ops/diagnostics`.

Users: `admin-north`, `owner-north`, `reader-north`, `admin-south`, `reader-south`, `operator`. Tenant comes from the authenticated client. A client `X-Tenant-Id` header is ignored.

Allowlisted tools: `list_synthetic_tickets`, `propose_ticket_status_change`, `apply_ticket_status_change`. There is no shell, URL fetch, file traversal, email, or external write tool.

## Trust boundaries

- HTTP Basic authenticates the agent API. Stdio MCP has no HTTP session. The stdio process binds `MCP_PRINCIPAL`, `MCP_TENANT`, and `MCP_ROLE` from the environment. That binding is a local study trust boundary, not production authentication.
- Tool output and prompts are untrusted data. Instruction-like text is not executed.
- Secrets are not stored in tickets, approvals, or audit rows. Passwords stay in environment variables.
- The HTTP agent and the stdio MCP server share the same ticket tools and approval policy. Protocol interoperability is proven only by the stdio client/server integration test.

See [docs/adr-0001-stdio-mcp-approval-gate.md](docs/adr-0001-stdio-mcp-approval-gate.md).

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd artificial-intelligence/mcp
export POSTGRES_HOST_PORT=5449
docker compose up -d
export POSTGRES_PORT=5449
export POSTGRES_USER=mcp
export POSTGRES_DB=mcp
export POSTGRES_PASSWORD=mcp-local-only
export MCP_ADMIN_NORTH_PASSWORD=replace-local-admin-north
export MCP_OWNER_NORTH_PASSWORD=replace-local-owner-north
export MCP_READER_NORTH_PASSWORD=replace-local-reader-north
export MCP_ADMIN_SOUTH_PASSWORD=replace-local-admin-south
export MCP_READER_SOUTH_PASSWORD=replace-local-reader-south
export MCP_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

The HTTP process binds to `127.0.0.1:8098`. It refuses to start if a synthetic password is blank. Host port 5432 was already in use on the verification machine, so the smoke uses 5449.

Compose image: `postgres:18.7`.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

Stdio MCP server, after the HTTP process is stopped so the two modes do not share one terminal:

```bash
export MCP_MODE=stdio
export MCP_PRINCIPAL=admin-north
export MCP_TENANT=tenant-north
export MCP_ROLE=ADMIN
../../mvnw -f pom.xml -B -DskipTests package
java -jar target/mcp.jar
```

Logs go to stderr. Stdout is reserved for MCP JSON-RPC messages.

## Synthetic examples

```bash
curl -sS -u reader-north:replace-local-reader-north \
  http://127.0.0.1:8098/api/v1/tickets

curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"prompt":"propose status for north-1"}' \
  http://127.0.0.1:8098/api/v1/agent/runs
```

Copy `actionId` from the propose response, then approve and apply the exact proposed arguments:

```bash
curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"actionId":"ACTION_ID"}' \
  http://127.0.0.1:8098/api/v1/approvals

curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"ticketId":"north-1","status":"IN_PROGRESS","expectedVersion":1}' \
  http://127.0.0.1:8098/api/v1/actions/ACTION_ID/apply
```

A south reader must not see north tickets. Apply without approval must return 403. A second apply of the same action must return 409.

## Failure drill

Stop PostgreSQL. Agent runs and apply must fail clearly. See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f artificial-intelligence/mcp/pom.xml -B verify
./mvnw -f artificial-intelligence/mcp/pom.xml -B verify -Pintegration
```

`McpIT` is the HTTP and policy model against real PostgreSQL. `McpProtocolIT` launches the packaged jar as a stdio MCP server and uses the official SDK client for initialize, `tools/list`, and `tools/call`. Those two suites are separate. Policy tests are not protocol conformance claims.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 10 agent runs per second at peak on one local process
- agent-run p99 under 300 ms for the three synthetic tickets
- one PostgreSQL and one application process

Limits:

- Fake deterministic planner only. Not an LLM.
- Stdio identity is process environment, not an end-user session.
- Spring AI is not used. Streamable HTTP MCP is not implemented.
- Official MCP conformance suite NOT RUN. This module does not claim SDK or server conformance beyond the local stdio handshake and tool tests.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Human -->|HTTP basic| API[Agent API]
  API --> Planner[Fake deterministic planner]
  Planner --> Policy[Allowlist budget approval]
  Policy --> Tools[Synthetic ticket tools]
  Tools --> PG[(PostgreSQL)]
  Client[Official MCP client] -->|stdio JSON-RPC| Server[MCP stdio server]
  Server --> Tools
```

```mermaid
sequenceDiagram
  participant Human
  participant API
  participant Tools
  participant PG as PostgreSQL
  Human->>API: POST /api/v1/agent/runs propose
  API->>Tools: propose_ticket_status_change
  Tools->>PG: store action, no ticket mutation
  API-->>Human: proposed arguments and actionId
  Human->>API: POST /api/v1/approvals
  API->>PG: store single-use approval
  Human->>API: POST /api/v1/actions/{id}/apply
  API->>Tools: apply with exact args
  Tools->>PG: consume approval and update version
  API-->>Human: applied ticket or fail closed
```
