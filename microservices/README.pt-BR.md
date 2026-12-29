# Microsserviços

Índice de estudo dos capítulos 8–13, 31–36. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Fronteiras de serviço e isolamento. Uma divisão de processo só se justifica por falha ou escala independente. Esta pasta não contém serviços.

## Pré-requisito

Sistemas distribuídos e Spring Boot.

## Checklist de conceitos

- Desenhe a fronteira de confiança e o dono do dado.
- Dê a cada dependência um timeout, um bulkhead e um orçamento de retry.
- Propague um correlation ID. Não coloque segredos ou dados pessoais nos logs.
- Autorize no recurso, não só na borda.
- Mantenha uma unidade implantável até a divisão pagar o custo operacional.

## Laboratórios e projetos

- Laboratórios: L08 bulkhead em [labs/legacy/Labs.java](../labs/legacy/Labs.java).
- Projetos: A plataforma de notificações mantém provedores falsos no processo e usa timeout e orçamento de retry: [case-studies/notification-platform](../case-studies/notification-platform/README.pt-BR.md). O agendador distribuído limita o pool de workers e rejeita tipos de job não permitidos: [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.pt-BR.md). O despacho de corridas limita a busca próxima com um bulkhead de semáforo: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md). L08 continua um modelo educacional de bulkhead.

## Exercício independente

Busca e checkout compartilham um pool de 20 threads. A latência da busca sobe para 2 segundos e o checkout começa a estourar timeout. Proponha a divisão em bulkhead, o comportamento de rejeição quando o pool de checkout estiver cheio e a métrica que mostra que os pools estão isolados.

## Trade-off ou cenário de erro

Um pool compartilhado é mais simples e deixa uma dependência lenta esgotar todos os chamadores. Um bulkhead desperdiça alguma capacidade ociosa e contém a falha.

## Fontes

- [W3C Trace Context](https://www.w3.org/TR/trace-context/) — verificado em 2026-12-28.
- [API de trace do OpenTelemetry](https://opentelemetry.io/docs/specs/otel/trace/api/) — verificado em 2026-12-28.

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
