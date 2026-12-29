# Kafka

Índice de estudo dos capítulos 20–25. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Eventos, chaves, ordenação, retries e dedup do consumidor. A imagem pinada é `apache/kafka:4.4.0`. O uso canônico de Kafka fica nos estudos de caso de reservas, notificações, mensagens privadas, feed de atividade social, busca de produtos, checkout de e-commerce, orquestração de pagamentos e recrutamento multi-inquilino ligados abaixo. Esta pasta continua um índice.

## Pré-requisito

Bancos de dados e sistemas distribuídos.

## Checklist de conceitos

- Defina schema, versão, ID do evento e chave de partição.
- Assuma entrega at-least-once na fronteira do broker.
- Faça dedup durável no consumidor.
- Documente retry, backoff e o caminho de falha terminal.
- Não afirme exactly-once só com base no broker.

## Laboratórios e projetos

- Laboratórios: L09 e L10 em [labs/legacy/sql_labs.py](../labs/legacy/sql_labs.py). L12 janelas por tempo de evento em [labs/legacy/Labs.java](../labs/legacy/Labs.java). São modelos locais, não um cluster Kafka.
- Projetos: As reservas de horário publicam um outbox transacional no Kafka e fazem dedup em uma inbox do consumidor: [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.pt-BR.md). A plataforma de notificações publica comandos aceitos e faz dedup dos eventos de entrega: [case-studies/notification-platform](../case-studies/notification-platform/README.pt-BR.md). As mensagens privadas publicam `message.persisted` com chave da conversa e fazem dedup da projeção de entrega: [case-studies/private-messaging](../case-studies/private-messaging/README.pt-BR.md). O feed de atividade social publica `post.created` com chave do autor e faz dedup do fan-out: [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.pt-BR.md). A busca de produtos publica `product.created`, `product.updated` e `product.deleted` com chave do id do produto e faz dedup do indexador: [case-studies/product-search](../case-studies/product-search/README.pt-BR.md). A entrega de vídeo mantém um outbox PostgreSQL no processo e não usa Kafka: [case-studies/video-delivery](../case-studies/video-delivery/README.pt-BR.md). O checkout de e-commerce publica eventos de checkout com chave do id do checkout e faz dedup da inbox da saga: [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.pt-BR.md). A orquestração de pagamentos publica eventos de pagamento com chave do id do pagamento e faz dedup da inbox: [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.pt-BR.md). O recrutamento multi-inquilino publica `application.status_changed` com chave do inquilino e da candidatura e faz dedup da inbox de notificação: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md). O despacho de corridas ignora sequências de localização atrasadas e duplicadas e não usa Kafka: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md). A ingestão de eventos aceita eventos sintéticos, publica `analytics.events` com chave do inquilino e agrega janelas por tempo de evento depois da checagem da inbox: [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.pt-BR.md). L09 e L10 continuam modelos SQLite, não esses serviços. L12 continua um modelo educacional de tempo de evento.

## Exercício independente

Uma reserva confirma e o processo cai antes de a linha do outbox ser marcada como enviada. O relay reinicia e publica de novo. Escreva a regra do consumidor que torna a segunda entrega um no-op, e o campo que precisa ser único.

## Trade-off ou cenário de erro

Ordenação por chave basta para um assento ou uma conta. Ordenação global no tópico custa vazão e raramente é o invariante.

## Fontes

- [Documentação do Apache Kafka](https://kafka.apache.org/documentation/) — verificado em 2026-12-28. O rodapé registra a linha de documentação 4.4. A ordem é garantida em uma partição, não entre partições.

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
