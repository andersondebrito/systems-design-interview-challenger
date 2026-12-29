# AI portfolio

Original summaries for the three AI modules. These pages do not claim production retrieval quality.

Portuguese: [ai.pt-BR.md](ai.pt-BR.md)

## Vector databases

Path: [artificial-intelligence/vector-databases](../../artificial-intelligence/vector-databases/README.md). Chapters 59, 18, 33. Status: integration-tested, 9 unit / 8 IT.

PostgreSQL with pgvector owns documents and embeddings. The embedder is a deterministic local fixture of dimension 8. Ranking a global top-k and then dropping unauthorized rows was rejected. Filters for tenant, live rows, ACL, and model version run before ranking.

Constraint: this is not a semantic-quality model. No paid embedding API is configured. Database errors already map to 503.

Questions:
1. Why is ACL applied before cosine ranking?
2. What happens if a vector has the wrong dimension or model version?
3. Which container image provides pgvector?

Failure drill: [missing or stopped pgvector](../../artificial-intelligence/vector-databases/docs/failure-drill.md).

```mermaid
flowchart LR
  Client --> API
  API --> PG[(PostgreSQL pgvector)]
```

## RAG

Path: [artificial-intelligence/rag](../../artificial-intelligence/rag/README.md). Chapters 60, 59, 33. Status: integration-tested, 11 / 9.

The knowledge base is synthetic. Retrieval follows the same ACL-before-rank rule. The default answer provider is an extractive stub. Calling a real LLM by default was rejected.

Constraint: the optional real provider stays off and needs explicit operator consent. Timeout and budget fixtures abstain without sleeping.

Questions:
1. When must the service abstain instead of answering?
2. What does a citation have to point to?
3. Why is the extractive stub not described as an LLM?

Failure drill: [RAG](../../artificial-intelligence/rag/docs/failure-drill.md).

## MCP agent

Path: [artificial-intelligence/mcp](../../artificial-intelligence/mcp/README.md). Chapters 61, 33, 35. Status: integration-tested, 15 / 6.

The planner is `fake-deterministic`. Tools use the official MCP Java SDK over stdio. HTTP `/api/v1` is the agent API, not an MCP endpoint. Letting the planner approve its own side effect was rejected. An independent approval gate checks amount, expiry, tenant, and replay.

Constraint: stdio identity comes from process environment. No real LLM is required.

Questions:
1. Which process owns tool approval?
2. Why is HTTP not described as MCP?
3. What happens if an approval is replayed?

Failure drill: [MCP agent](../../artificial-intelligence/mcp/docs/failure-drill.md).
