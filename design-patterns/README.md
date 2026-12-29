# Design patterns

Study index for chapters 56–62. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Use a pattern only when it removes a concrete failure or coupling. This folder holds study notes, not a pattern catalog copied from the book.

## Prerequisite

Java, chapters 26–30, and the data and event weeks.

## Concept checklist

- Name the invariant the pattern protects.
- Prefer a domain rule over a framework annotation when the rule must hold without Spring.
- Keep adapters at the boundary. Do not leak HTTP or SQL types into the domain.
- Reject a pattern that adds a network hop without a failure story.
- Record the rejected alternative in an ADR.

## Labs and projects

- Labs: L06 fake payment provider and L14 approval gate show boundary fakes. Sources: [labs/legacy/Labs.java](../labs/legacy/Labs.java), [labs/legacy/ai_labs.py](../labs/legacy/ai_labs.py).
- Projects: Canonical case studies stay under [case-studies/](../case-studies/README.md). Multi-tenant recruitment uses a transactional outbox and server-side tenant authorization: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md). Vector databases keep embedding behind a provider interface and filter ACL in SQL before ranking: [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.md). RAG keeps answering behind a provider interface, treats retrieved text as untrusted data, and returns citations or abstention: [artificial-intelligence/rag](../artificial-intelligence/rag/README.md). The MCP agent keeps tool execution behind an allowlist and an independent approval gate: [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.md).

## Independent exercise

A reservation write must update a row and notify a search index. Sketch two designs: dual write from the request thread, and a transactional outbox. For each, describe the crash window and the duplicate the consumer must tolerate.

## Trade-off or error scenario

An outbox makes the database the source of truth and accepts at-least-once delivery. A dual write looks simpler and can commit the row while losing the event.

## Sources

- Repository contract for outbox and idempotency: [AGENTS.md](../AGENTS.md).
- [ADR template](../docs/adrs/TEMPLATE.md).

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
