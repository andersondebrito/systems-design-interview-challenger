# Fundamentos

Índice de estudo dos capítulos 1–7. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Requisitos, forma da API e estimativas de capacidade. Esta pasta é um índice de estudo. O código executável fica nos laboratórios e, depois, em um módulo canônico.

## Pré-requisito

Nenhum. Comece aqui.

## Checklist de conceitos

- Separe requisitos funcionais de metas de latência, disponibilidade e consistência.
- Escreva o contrato da API com versionamento, validação e formato de erro antes de escolher o armazenamento.
- Estime capacidade com unidades: requisições por segundo, bytes do payload, dias de retenção e fator de pico.
- Aplique a lei de Little como L = λW, com λ em requisições/segundo e W em segundos, para L ser a quantidade de requisições em voo.
- Declare SLO e custo hipotéticos como hipotéticos. Não invente vazão medida.

## Laboratórios e projetos

- Laboratórios: L01 reserva e replay HTTP em [labs/legacy/Labs.java](../labs/legacy/Labs.java). Catálogo: [labs/README.md](../labs/README.md).
- Projetos: As reservas de horário implementam reter, confirmar e cancelar: [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.pt-BR.md). As mensagens privadas declaram uma API versionada, erros de participação e premissas hipotéticas de SLO: [case-studies/private-messaging](../case-studies/private-messaging/README.pt-BR.md). A entrega de vídeo declara premissas hipotéticas de upload e reprodução: [case-studies/video-delivery](../case-studies/video-delivery/README.pt-BR.md). O checkout de e-commerce declara premissas hipotéticas de create e saga: [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.pt-BR.md). A orquestração de pagamentos declara premissas hipotéticas de autorização e reconciliação: [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.pt-BR.md). O livro-razão financeiro declara premissas hipotéticas de lançamento e reconciliação: [case-studies/financial-ledger](../case-studies/financial-ledger/README.pt-BR.md). O recrutamento multi-inquilino declara premissas hipotéticas de escrita: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md). O despacho de corridas declara premissas hipotéticas de localização e oferta: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md). A ingestão de eventos declara premissas hipotéticas de aceite e agregação: [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.pt-BR.md). A receita em quarentena em `labs/legacy/examples/spring-recipe/` não é esse projeto. L01 continua um modelo educacional.

## Exercício independente

Um help desk recebe 40 criações de chamado por segundo no pico. O tempo médio no serviço é 250 ms. Calcule as requisições em voo com a lei de Little, mostre o cancelamento de unidades e recalcule se a média sobe para 2 segundos porque uma dependência fica lenta. Escreva a decisão de controle de admissão antes que a fila cresça sem limite.

## Trade-off ou cenário de erro

Um timeout curto protege o chamador e pode gerar trabalho duplicado se o cliente repetir uma requisição que já teve sucesso. Combine o timeout com uma chave de idempotência no escopo do chamador, como L01 faz em processo.

## Fontes

- [RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457.html) — verificado em 2026-12-28.
- A página ACM da lei de Little `https://dl.acm.org/doi/10.1145/1435417.1435432` devolveu HTTP 403 em 2026-12-28. A fórmula acima é o enunciado usual L = λW; a página ACM fica marcada como não verificada.

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
