# Spring Boot

Índice de estudo dos capítulos 1–7, 31–36, 56–62. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

APIs HTTP no baseline do repositório: Spring Boot 4.2.1, Java 21, bind em loopback, Problem Details e probes de saúde. As aplicações registradas ficam em `case-studies/`.

## Pré-requisito

Fundamentos e Java.

## Checklist de conceitos

- Versione rotas sob `/api/v1` e valide a entrada.
- Devolva Problem Details consistente e um correlation ID.
- Faça bind em loopback. Mantenha usuários sintéticos explícitos.
- Exponha health e readiness. Não publique endpoints de debug.
- Mantenha a especificação OpenAPI alinhada aos testes.

## Laboratórios e projetos

- Laboratórios: Replay HTTP de L01 em [labs/legacy/Labs.java](../labs/legacy/Labs.java). A receita Spring está em quarentena e NOT RUN: [labs/legacy/examples/spring-recipe/QUARANTINE.md](../labs/legacy/examples/spring-recipe/QUARANTINE.md).
- Projetos: As aplicações Spring Boot incluem o encurtador de URL: [case-studies/url-shortener](../case-studies/url-shortener/README.pt-BR.md), o limitador de taxa distribuído: [case-studies/distributed-rate-limiter](../case-studies/distributed-rate-limiter/README.pt-BR.md), as reservas de horário: [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.pt-BR.md), a plataforma de notificações: [case-studies/notification-platform](../case-studies/notification-platform/README.pt-BR.md), o agendador distribuído de jobs: [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.pt-BR.md), as mensagens privadas: [case-studies/private-messaging](../case-studies/private-messaging/README.pt-BR.md), o feed de atividade social: [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.pt-BR.md) a busca de produtos: [case-studies/product-search](../case-studies/product-search/README.pt-BR.md) a entrega de vídeo: [case-studies/video-delivery](../case-studies/video-delivery/README.pt-BR.md), o checkout de e-commerce: [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.pt-BR.md), a orquestração de pagamentos: [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.pt-BR.md) o livro-razão financeiro: [case-studies/financial-ledger](../case-studies/financial-ledger/README.pt-BR.md) o recrutamento multi-inquilino: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md), o despacho de corridas: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md), a ingestão de eventos: [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.pt-BR.md) os bancos vetoriais: [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.pt-BR.md), o RAG: [artificial-intelligence/rag](../artificial-intelligence/rag/README.pt-BR.md) e o agente MCP: [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.pt-BR.md).

## Exercício independente

Desenhe `POST /api/v1/reservations` com `Idempotency-Key`. Liste os status de criação, replay, conflito de payload e falha de validação. Declare o timeout da dependência de saída e o orçamento de retry.

## Trade-off ou cenário de erro

Um timeout generoso no cliente espera um sucesso lento. Um timeout curto com retry precisa de idempotência, senão a segunda tentativa pode criar uma segunda reserva.

## Fontes

- [Requisitos de sistema do Spring Boot 4.2.1](https://docs.spring.io/spring-boot/4.2.1/system-requirements.html) — verificado em 2026-12-28. Java 17 a 27.
- [Endpoints do Actuator do Spring Boot](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html) — verificado em 2026-12-28. O caminho versionado `/4.2.1/reference/actuator/endpoints.html` redirecionou para cá.
- [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457.html) — verificado em 2026-12-28.

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
