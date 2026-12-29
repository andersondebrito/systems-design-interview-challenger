# Java

Índice de estudo dos capítulos 26–30. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Concorrência em Java 21, limites de recursos e testes. O JDK baseline é 21. Java 25 é somente compatibilidade.

## Pré-requisito

Fundamentos.

## Checklist de conceitos

- Limite pools de threads, filas, corpos de requisição e timeouts.
- Injete um Clock. Não use sleep nos testes.
- Use latches ou barreiras e uma espera limitada nos testes de concorrência.
- Mantenha invariantes de domínio no pacote de domínio quando um módulo existir.
- Trate virtual threads como ferramenta de escalonamento, não como permissão para criar trabalho sem limite.

## Laboratórios e projetos

- Laboratórios: L07 transferência atômica e L08 bulkhead em [labs/legacy/Labs.java](../labs/legacy/Labs.java). Execute com [labs/README.md](../labs/README.md).
- Projetos: Diretório planejado do módulo Java: `java/` hoje contém apenas este índice. O teste de concorrência do limitador vive em [case-studies/distributed-rate-limiter](../case-studies/distributed-rate-limiter/README.pt-BR.md). O teste de retenção paralela das reservas vive em [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.pt-BR.md). O teste de reivindicação concorrente do agendador vive em [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.pt-BR.md). O teste de envio concorrente de mensagens privadas vive em [case-studies/private-messaging](../case-studies/private-messaging/README.pt-BR.md). O teste de follow concorrente e post idempotente do feed de atividade social vive em [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.pt-BR.md). O teste de criação concorrente da busca de produtos vive em [case-studies/product-search](../case-studies/product-search/README.pt-BR.md). O teste de criação concorrente da entrega de vídeo vive em [case-studies/video-delivery](../case-studies/video-delivery/README.pt-BR.md). O teste de estoque limitado concorrente do checkout de e-commerce vive em [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.pt-BR.md). O teste de captura e reembolso concorrentes da orquestração de pagamentos vive em [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.pt-BR.md). O teste de transferência concorrente do livro-razão financeiro vive em [case-studies/financial-ledger](../case-studies/financial-ledger/README.pt-BR.md). O teste de status concorrente do recrutamento multi-inquilino vive em [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md). O teste de criação concorrente do despacho de corridas vive em [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md). O teste de ingestão duplicada concorrente da ingestão de eventos vive em [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.pt-BR.md). O teste de source id concorrente dos bancos vetoriais vive em [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.pt-BR.md). O teste de source id concorrente do RAG vive em [artificial-intelligence/rag](../artificial-intelligence/rag/README.pt-BR.md). O teste de apply concorrente do MCP vive em [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.pt-BR.md). L07 continua um modelo educacional de transferência em memória. L08 continua um modelo educacional de bulkhead.

## Exercício independente

Um handler aceita no máximo 32 reservas concorrentes e rejeita o restante na hora. Escreva o limite do semáforo, o status de rejeição e o teste que prova que uma tarefa com falha ainda libera a permissão. Não use Thread.sleep.

## Trade-off ou cenário de erro

Uma fila sem limite esconde a sobrecarga até a memória falhar. Uma fila limitada falha rápido e obriga o chamador a repetir ou descartar carga.

## Fontes

- [Documentação do JDK 21](https://docs.oracle.com/en/java/javase/21/) — verificado em 2026-12-28.
- Pins da toolchain: [docs/adrs/0001-toolchain.md](../docs/adrs/0001-toolchain.md).

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
