# Docker

Índice de estudo dos capítulos 31–36. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Imagens locais e arquivos Compose ligados a localhost. Não existe um Compose global que suba todas as aplicações.

## Pré-requisito

Setup de Java e Spring Boot do README raiz.

## Checklist de conceitos

- Pine tags de imagem. Não use `latest`.
- Execute a imagem da aplicação como usuário non-root.
- Publique portas somente em `127.0.0.1`.
- Mantenha credenciais em variáveis de ambiente, não na imagem.
- Dê a cada app o próprio arquivo Compose quando esse app existir.

## Laboratórios e projetos

- Laboratórios: Nenhum laboratório Docker foi executado ainda. O Compose da receita em quarentena está documentado em [labs/legacy/examples/spring-recipe/QUARANTINE.md](../labs/legacy/examples/spring-recipe/QUARANTINE.md) e não deve ser iniciado como setup do repositório.
- Projetos: Os nomes de imagem pinados estão em [docs/adrs/0001-toolchain.md](../docs/adrs/0001-toolchain.md). A entrega de vídeo publica PostgreSQL e Silo em loopback e inclui um Dockerfile sem root: [case-studies/video-delivery](../case-studies/video-delivery/README.pt-BR.md). O checkout de e-commerce publica PostgreSQL e Kafka em loopback: [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.pt-BR.md). A orquestração de pagamentos publica PostgreSQL e Kafka em loopback: [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.pt-BR.md). O livro-razão financeiro publica PostgreSQL em loopback: [case-studies/financial-ledger](../case-studies/financial-ledger/README.pt-BR.md). O recrutamento multi-inquilino publica PostgreSQL e Kafka em loopback: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md). O despacho de corridas publica PostgreSQL e Redis em loopback: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md). A ingestão de eventos publica PostgreSQL e Kafka em loopback: [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.pt-BR.md). Os bancos vetoriais publicam `pgvector/pgvector:1.0.0-pg18` em loopback: [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.pt-BR.md). O RAG publica `pgvector/pgvector:1.0.0-pg18` em loopback: [artificial-intelligence/rag](../artificial-intelligence/rag/README.pt-BR.md). O agente MCP publica `postgres:18.7` em loopback: [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.pt-BR.md). O build da imagem Docker ficou NOT RUN.

## Exercício independente

Escreva um serviço Compose para PostgreSQL que publique somente `127.0.0.1:5432`, use senha por ambiente e pine `postgres:18.7`. Liste o que você não colocará na imagem.

## Trade-off ou cenário de erro

Uma tag flutuante é conveniente e pode mudar sem aviso. Um patch pinado é reproduzível e precisa ser atualizado de propósito.

## Fontes

- [Documentação do Docker Compose](https://docs.docker.com/compose/) — verificado em 2026-12-28.
- [Primeiros passos com Docker](https://docs.docker.com/get-started/) — verificado em 2026-12-28.

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
