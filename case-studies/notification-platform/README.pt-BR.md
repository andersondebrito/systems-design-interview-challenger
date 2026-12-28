# Plataforma de notificações

Estudo de caso canônico de orquestração assíncrona de notificações. Capítulos: 39 primeiro, depois 21, 22 e 23. Os laboratórios L08, L09 e L10 são modelos educacionais. Eles não provam as restrições PostgreSQL, o relay Kafka, a inbox do consumidor nem os provedores falsos deste serviço.

English: [README.md](README.md)

Este módulo não envia e-mail, SMS ou push reais. Os adaptadores de canal são falsos e locais.

## O que faz

- `POST /api/v1/notifications` aceita modelo, canal, destinatário sintético e payload. `Idempotency-Key` é obrigatório. A resposta é `202` e `PENDING`.
- `GET /api/v1/notifications/{id}` devolve uma notificação do chamador.
- `POST /api/v1/notifications/{id}/retry` é só para operador. Reabre uma notificação `FAILED` e grava auditoria.
- As rotas `/api/v1/ops` mostram o backlog, listam dead letters e repetem um evento gravado.

Os estados são `PENDING`, `PROCESSING`, `SENT`, `RETRY_SCHEDULED`, `FAILED` e `UNKNOWN`. `202` significa aceito. `SENT` significa que o provedor falso aceitou a entrega.

O consentimento é verificado antes do aceite e de novo antes do envio. Modelos e destinatários inválidos são rejeitados. Chaves e valores do payload têm limite. Os logs registram o ID e o canal, não o texto do payload.

Os falsos de EMAIL e PUSH honram um token de idempotência. SMS não. Um timeout depois do aceite em SMS vira `UNKNOWN` e não é reenviado.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/notification-platform
export POSTGRES_HOST_PORT=5434
docker compose up -d
export POSTGRES_PORT=5434
export POSTGRES_PASSWORD=notifications-local-only
export NOTIFICATION_CLIENT_A_PASSWORD=replace-local-client-a
export NOTIFICATION_CLIENT_B_PASSWORD=replace-local-client-b
export NOTIFICATION_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8083`. Ele recusa iniciar se uma senha sintética estiver em branco. O Compose publica PostgreSQL e Kafka só em loopback. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usou 5434.

Saúde: `GET /actuator/health`. A prontidão verifica o banco.

OpenAPI: `GET /v3/api-docs`.

CLI de backlog:

```bash
NOTIFICATION_OPERATOR_PASSWORD=replace-local-operator bash scripts/backlog.sh
```

## Exemplos sintéticos

```bash
curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-notify-a1' \
  -d '{"templateId":"welcome","channel":"EMAIL","recipient":"user-a@example.test","payload":{"name":"Ada"}}' \
  http://127.0.0.1:8083/api/v1/notifications
```

## Contexto

```mermaid
flowchart LR
  Client --> API[Notificações em loopback]
  API --> PG[(PostgreSQL)]
  API --> Relay[Relay do outbox]
  Relay --> Kafka[(Kafka)]
  Kafka --> Worker[Worker de entrega]
  Worker --> Fake[E-mail SMS push falsos]
  Worker --> PG
```

## Aceitar e depois entregar

```mermaid
sequenceDiagram
  participant C as Cliente
  participant A as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  participant W as Worker
  participant F as Provedor falso
  C->>A: POST /api/v1/notifications
  A->>P: grava PENDING e outbox
  A-->>C: 202 PENDING
  R->>K: publica notification.accepted
  K->>W: consome com dedup na inbox
  W->>F: envia com token de entrega
  W->>P: SENT ou RETRY_SCHEDULED ou FAILED ou UNKNOWN
```

## Contrato de evento

Tópico `notification.events`. A chave de partição é o destinatário. Versão de esquema 1. A ordem vale por destinatário, não no tópico inteiro.

| Campo | Significado |
| --- | --- |
| `eventId` | UUID estável gerado com a linha do outbox |
| `eventType` | `notification.accepted`, `notification.retry_due`, `notification.retry_scheduled`, `notification.sent`, `notification.failed`, `notification.unknown` |
| `eventVersion` | `1` |
| `occurredAt` | Instante UTC |
| `correlationId` | ID de correlação do pedido |
| `notificationId` | UUID da notificação |
| `recipient` | Destinatário sintético |
| `status` | Estado resultante |

## Premissas

Estes números são premissas hipotéticas de estudo. Não são medições.

| Item | Premissa |
| --- | --- |
| Orçamento de retry | 3 tentativas, atraso base de 2 segundos, jitter determinístico de até 1000 ms |
| Timeout do provedor | 2 segundos |
| SLO local | Um aceite em loopback completa contra um PostgreSQL local. A entrega é assíncrona |
| Kafka | Um broker local. Timeout de publicação de 5 segundos |
| Custo | Um PostgreSQL local e um Kafka local. Nenhuma conta de nuvem é estimada |

## Trade-offs

Veja [docs/adr-0001-accepted-versus-delivered.md](docs/adr-0001-accepted-versus-delivered.md).

## Limites

- Um processo, um PostgreSQL, um broker Kafka, falsos no processo.
- Nenhum provedor real de SMTP, SMS ou push.
- `UNKNOWN` exige reconciliação manual.
- Sem garantia de produção.

## Drill de falha

[docs/failure-drill.md](docs/failure-drill.md)

## Runbook de recuperação

1. Se o Kafka estiver fora, os aceites ainda confirmam com linhas de outbox não publicadas.
2. Restaure o Kafka.
3. O relay republica as linhas não publicadas. A inbox ignora um `eventId` repetido.
4. Inspecione dead letters como `operator`, autorize o replay e repita um evento gravado.

## Testes

```bash
./mvnw -f case-studies/notification-platform/pom.xml -B verify
./mvnw -f case-studies/notification-platform/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7 e Kafka 4.4.0 com Testcontainers.
