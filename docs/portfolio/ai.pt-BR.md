# Portfólio de IA

Resumos originais dos três módulos de IA. Estas páginas não afirmam qualidade de recuperação de produção.

English: [ai.md](ai.md)

## Bancos vetoriais

Caminho: [artificial-intelligence/vector-databases](../../artificial-intelligence/vector-databases/README.pt-BR.md). Capítulos 59, 18, 33. Status: integration-tested, 9 unidade / 8 IT.

O PostgreSQL com pgvector é o dono dos documentos. O embedder é um fixture local determinístico de dimensão 8. Rankear um top-k global e depois descartar linhas não autorizadas foi recusado.

Perguntas:
1. Por que a ACL é aplicada antes do ranking por cosseno?
2. O que acontece se o vetor tiver dimensão ou versão de modelo errada?
3. Qual imagem fornece o pgvector?

Drill: [pgvector ausente ou parado](../../artificial-intelligence/vector-databases/docs/failure-drill.md).

```mermaid
flowchart LR
  Cliente --> API
  API --> PG[(PostgreSQL pgvector)]
```

## RAG

Caminho: [artificial-intelligence/rag](../../artificial-intelligence/rag/README.pt-BR.md). Capítulos 60, 59, 33. Status: integration-tested, 11 / 9.

A base é sintética. O provedor padrão é um stub extrativo. Chamar um LLM real por padrão foi recusado.

Perguntas:
1. Quando o serviço deve se abster em vez de responder?
2. Para onde uma citação precisa apontar?
3. Por que o stub extrativo não é descrito como LLM?

Drill: [RAG](../../artificial-intelligence/rag/docs/failure-drill.md).

## Agente MCP

Caminho: [artificial-intelligence/mcp](../../artificial-intelligence/mcp/README.pt-BR.md). Capítulos 61, 33, 35. Status: integration-tested, 15 / 6.

O planejador é `fake-deterministic`. As ferramentas usam o SDK Java oficial do MCP em stdio. Deixar o planejador aprovar o próprio efeito foi recusado.

Perguntas:
1. Qual processo é dono da aprovação da ferramenta?
2. Por que o HTTP não é descrito como MCP?
3. O que acontece se uma aprovação for reexecutada?

Drill: [agente MCP](../../artificial-intelligence/mcp/docs/failure-drill.md).
