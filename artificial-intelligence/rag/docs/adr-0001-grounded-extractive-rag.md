# ADR 0001 — Grounded extractive RAG with ACL-filtered pgvector retrieval

## Status

Accepted for the local study module.

## Context

Chapter 60 asks for retrieval-augmented generation with grounding and evaluation. Chapter 59 covers vector retrieval. Chapter 33 covers service boundaries. Lab L13 is an in-process educational model of cosine order plus tenant and deletion filters. This module needs a runnable local service with synthetic fixtures, citations, and abstention.

The vector-databases module already stores synthetic documents in PostgreSQL pgvector and filters ACL before ranking. RAG should reuse that approach by design, without a Maven dependency or a copied library.

## Decision

- Keep an independent Spring Boot module under `artificial-intelligence/rag/`.
- Use PostgreSQL pgvector for exact cosine retrieval after tenant, ACL, deletion, and embedding-identity filters.
- Default to a deterministic local fixture embedder and an extractive stub answer provider.
- Do not add Spring AI. The default path does not need a model client. A compatible Spring AI 2.1.x BOM exists for Spring Boot 4.2, but it is unused here.
- Keep the optional real provider off. Require explicit enablement and operator consent. This increment does not transmit prompts to an external service.
- Return a structured answer with citations and an abstained flag. Reject unsupported citation IDs. Abstain when evidence is missing or conflicting.
- Assemble prompts as separate system, user, and data parts. Treat retrieved text as untrusted.

## Consequences

- Answers are lexical extracts from authorized chunks, not claims of LLM intelligence.
- Evaluation metrics on the fixed synthetic set measure retrieval and grounding rules, not semantic quality.
- A later increment can add a consented real provider without changing the citation and abstention contract.
- No production retrieval, generation, or cost guarantee is claimed.
