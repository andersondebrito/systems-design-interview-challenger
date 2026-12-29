# ADR 0001 — Stdio MCP server with an independent approval gate

## Status

Accepted for the local study module.

## Context

Chapter 61 asks for an AI agent and Model Context Protocol tools. Chapters 33 and 35 cover service boundaries and operational controls. Lab L14 is an in-process educational approval gate. This module needs a runnable local agent, synthetic ticket tools, and a real MCP transport.

The official MCP specification defines stdio and Streamable HTTP. The official Java SDK 2.2.1 ships stdio in `io.modelcontextprotocol.sdk:mcp`. Spring WebMVC transports live in Spring AI, which this repository does not add.

## Decision

- Keep an independent Spring Boot module under `artificial-intelligence/mcp/`.
- Use official SDK 2.2.1 and stdio. Do not invent HTTP routes labeled as MCP.
- Default to a fake deterministic planner. Do not require a real LLM.
- Bind apply to an independent approval of the exact tool name, normalized arguments, principal, expiry, and single-use action id.
- Keep the HTTP agent API separate from the stdio protocol path.
- Store tickets, actions, approvals, and audit in PostgreSQL with Flyway.

## Consequences

- Stdio identity comes from process environment. That is acceptable only for this local study server.
- The HTTP agent calls the same ticket tools in process. Protocol interoperability is shown by the stdio integration test, not by the HTTP routes.
- Streamable HTTP, Spring AI, and the official conformance suite remain unused.
- No production agent, tool, or security guarantee is claimed.
