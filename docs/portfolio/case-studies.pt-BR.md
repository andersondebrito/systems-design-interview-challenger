# Portfólio de estudos de caso

Resumos originais e curtos. Os runbooks completos ficam no README de cada módulo. Evidência: [matriz de verificação](../evidence/verification-matrix.md).

English: [case-studies.md](case-studies.md)

## Encurtador de URL

Caminho: [case-studies/url-shortener](../../case-studies/url-shortener/README.pt-BR.md). Capítulos 37, 5, 10, 17. Status: integration-tested, 27 unidade / 7 IT.

O PostgreSQL é o dono dos links. O Redis é cache. IDs sequenciais foram recusados porque são fáceis de enumerar. O redirect autenticado não deve ser publicado em um host confiável sem revisão de abuso. A auditoria de 2026-12-29 registrou create com HTTP 500 quando o PostgreSQL caiu.

Perguntas:
1. Qual armazenamento é a fonte da verdade depois que o Redis para?
2. Por que o redirect usa `Cache-Control: private, no-store`?
3. O que a readiness deve devolver se o PostgreSQL estiver inacessível?

Drill: [Redis indisponível](../../case-studies/url-shortener/docs/failure-drill.md).

```mermaid
flowchart LR
  Cliente --> API
  API --> PG[(PostgreSQL)]
  API --> Redis[(cache Redis)]
```

## Limitador de taxa

Caminho: [case-studies/distributed-rate-limiter](../../case-studies/distributed-rate-limiter/README.pt-BR.md). Capítulos 38, 12, 13, 27. Status: integration-tested, 12 / 6.

O Redis Lua é o dono do token bucket compartilhado. Um contador só no processo foi recusado. Fail-closed é o padrão.

Perguntas:
1. Por que a atualização do token precisa ser atômica no Redis?
2. Quando fail-open é aceitável?
3. O que uma rota fail-closed devolve se o Redis cair?

Drill: [Redis indisponível](../../case-studies/distributed-rate-limiter/docs/failure-drill.md).

## Reservas de horário

Caminho: [case-studies/appointment-reservations](../../case-studies/appointment-reservations/README.pt-BR.md). Capítulos 46, 7, 14, 23, 28. Status: integration-tested, 10 / 7.

O PostgreSQL é o dono dos horários e holds. Last-write-wins foi recusado. A auditoria registrou listagem de slots com HTTP 500 quando o PostgreSQL caiu.

Perguntas:
1. Qual restrição impede dois holds confirmados no mesmo horário?
2. Por que um hold pode ter sucesso com o Kafka pausado?
3. Como a idempotência fica ligada ao chamador?

Drill: [Kafka indisponível](../../case-studies/appointment-reservations/docs/failure-drill.md).

## Plataforma de notificações

Caminho: [case-studies/notification-platform](../../case-studies/notification-platform/README.pt-BR.md). Capítulos 39, 21, 22, 23. Status: integration-tested, 10 / 7.

O PostgreSQL é o dono dos comandos. Os provedores são fake. Enviar dentro do HTTP foi recusado.

Perguntas:
1. O que é gravado antes do accept HTTP?
2. Como o inbox impede um envio duplicado?
3. O que acontece com o outbox enquanto o Kafka está pausado?

Drill: [Kafka indisponível após accept](../../case-studies/notification-platform/docs/failure-drill.md).

## Agendador de jobs

Caminho: [case-studies/distributed-job-scheduler](../../case-studies/distributed-job-scheduler/README.pt-BR.md). Capítulos 40, 11, 12, 27. Status: integration-tested, 11 / 7.

O PostgreSQL é o dono de leases e fencing. Um timer só no processo foi recusado. A cobertura de linhas de domínio foi a menor, 81.6%.

Perguntas:
1. O que o vencimento de um lease não prova?
2. Por que a geração de fencing é gravada com o efeito?
3. O que os workers devem fazer com o PostgreSQL pausado?

Drill: [PostgreSQL indisponível](../../case-studies/distributed-job-scheduler/docs/failure-drill.md).

## Mensagens privadas

Caminho: [case-studies/private-messaging](../../case-studies/private-messaging/README.pt-BR.md). Capítulos 41, 5, 21, 22, 33. Status: integration-tested, 9 / 8.

O PostgreSQL é o dono das sequências. Paginação por offset foi recusada.

Perguntas:
1. Por que a sequência é atribuída no banco?
2. O que PERSISTED significa com o Kafka pausado?
3. Como o histórico por keyset permanece estável?

Drill: [Kafka indisponível após persistir](../../case-studies/private-messaging/docs/failure-drill.md).

## Feed de atividade social

Caminho: [case-studies/social-activity-feed](../../case-studies/social-activity-feed/README.pt-BR.md). Capítulos 42, 10, 16, 17, 22. Status: integration-tested, 9 / 10.

O PostgreSQL é o dono do grafo e da inbox. O Redis não é a fonte da verdade.

Perguntas:
1. Quando uma escrita de celebridade evita fan-out completo?
2. O que uma página Redis velha pode mostrar?
3. Por que o create pode ter sucesso com o Kafka pausado?

Drill: [Kafka indisponível após create](../../case-studies/social-activity-feed/docs/failure-drill.md).

## Busca de produtos

Caminho: [case-studies/product-search](../../case-studies/product-search/README.pt-BR.md). Capítulos 43, 18, 19, 22. Status: integration-tested, 9 / 7.

O PostgreSQL é o dono do catálogo. O OpenSearch é projeção. Buscar só no índice foi recusado.

Perguntas:
1. Qual armazenamento recria o índice?
2. Por que o filtro de autorização vem antes do ranking, se essa regra existir?
3. O que um cursor PIT protege?

Drill: [OpenSearch indisponível](../../case-studies/product-search/docs/failure-drill.md).

## Entrega de vídeo

Caminho: [case-studies/video-delivery](../../case-studies/video-delivery/README.pt-BR.md). Capítulos 44, 4, 18, 32. Status: integration-tested, 9 / 5.

O PostgreSQL é o dono dos metadados. O FFmpeg não é usado. O transcoder é simulado.

Perguntas:
1. Por que os metadados continuam legíveis com o object store pausado?
2. O que uma URL assinada autoriza?
3. Qual passo é simulado em vez de encode real?

Drill: [object store indisponível](../../case-studies/video-delivery/docs/failure-drill.md).

## Checkout de e-commerce

Caminho: [case-studies/ecommerce-checkout](../../case-studies/ecommerce-checkout/README.pt-BR.md). Capítulos 45, 20, 23, 24. Status: integration-tested, 10 / 9.

Uma saga orquestrada é o dono do estado. Two-phase commit distribuído foi recusado. O pagamento é fake.

Perguntas:
1. Qual passo é compensado se o pagamento falhar?
2. Por que o schema de estoque é isolado?
3. Como o inbox impede um evento duplicado da saga?

Drill: [pausa do Kafka no checkout](../../case-studies/ecommerce-checkout/docs/failure-drill.md).

## Orquestração de pagamentos

Caminho: [case-studies/payment-orchestration](../../case-studies/payment-orchestration/README.pt-BR.md). Capítulos 47, 5, 22, 23, 24. Status: integration-tested, 10 / 8.

O PostgreSQL é o dono do estado. Webhook sem assinatura foi recusado. Não há dados reais de cartão.

Perguntas:
1. Por que o timestamp do webhook é conferido?
2. O que acontece com um callback fora de ordem?
3. Como um callback duplicado é ignorado?

Drill: [pausa do Kafka no create](../../case-studies/payment-orchestration/docs/failure-drill.md).

## Livro-razão financeiro

Caminho: [case-studies/financial-ledger](../../case-studies/financial-ledger/README.pt-BR.md). Capítulos 48, 14, 15, 19. Status: integration-tested, 6 / 9.

O PostgreSQL é o dono dos journals imutáveis. Atualizar saldo no lugar foi recusado. Isto não é um banco.

Perguntas:
1. Por que journals postados são imutáveis?
2. Qual trava ou restrição impede um overdraft concorrente?
3. O que a readiness deve fazer com o PostgreSQL pausado?

Drill: [pausa do PostgreSQL](../../case-studies/financial-ledger/docs/failure-drill.md).

## Recrutamento multi-inquilino

Caminho: [case-studies/multi-tenant-recruitment](../../case-studies/multi-tenant-recruitment/README.pt-BR.md). Capítulos 49, 20, 33, 56, 57. Status: integration-tested, 6 / 9.

O PostgreSQL é o dono com chaves de tenant. Um header de tenant enviado pelo cliente não é confiado.

Perguntas:
1. De onde o tenant é obtido?
2. O que uma leitura de outro tenant devolve?
3. Por que a linha do pipeline guarda uma versão otimista?

Drill: [pausa do Kafka no create](../../case-studies/multi-tenant-recruitment/docs/failure-drill.md).

## Despacho de corridas

Caminho: [case-studies/ride-dispatch](../../case-studies/ride-dispatch/README.pt-BR.md). Capítulos 50, 10, 12, 17, 32. Status: integration-tested, 10 / 6.

O PostgreSQL é o dono da atribuição. O Redis é índice derivado.

Perguntas:
1. Qual armazenamento decide quem foi atribuído?
2. O que a busca próxima faz se o Redis parar?
3. Por que a sequência de localização é conferida?

Drill: [Redis indisponível](../../case-studies/ride-dispatch/docs/failure-drill.md).

## Ingestão de eventos

Caminho: [case-studies/event-ingestion-analytics](../../case-studies/event-ingestion-analytics/README.pt-BR.md). Capítulos 51, 21, 22, 27, 35. Status: integration-tested, 11 / 11.

O PostgreSQL é o dono do accept durável. Commitar o offset antes do inbox foi recusado. A auditoria registrou accept com HTTP 500 quando o PostgreSQL caiu.

Perguntas:
1. Por que o accept é durável antes do publish no Kafka?
2. Como um event id duplicado é tratado?
3. O que acontece com JSON inválido?

Drill: [Kafka indisponível após accept](../../case-studies/event-ingestion-analytics/docs/failure-drill.md).
