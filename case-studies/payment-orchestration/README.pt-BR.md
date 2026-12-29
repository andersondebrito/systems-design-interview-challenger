# Orquestração de pagamentos

Estudo de caso canônico de um fluxo sintético de pagamento. Capítulos: 47 primeiro, depois 5, 22, 23 e 24. Os labs L06, L09 e L10 são modelos educacionais. Eles não provam os schemas PostgreSQL, o relay Kafka, o provedor falso nem o webhook assinado deste serviço.

English: [README.md](README.md)

Este módulo é um monólito modular. Os valores são unidades menores sintéticas em USD. Não há números de cartão, trilhos de pagamento nem alegação de PCI.

## O que faz

- `POST /api/v1/payments` autoriza um pagamento. `Idempotency-Key` é obrigatório.
- `POST /api/v1/payments/{id}/capture` captura um pagamento `AUTHORIZED`.
- `POST /api/v1/payments/{id}/refund` reembolsa um valor limitado de um pagamento `CAPTURED`. Reembolsos parciais permanecem `CAPTURED` até o valor capturado ser totalmente reembolsado; então o pagamento vira `REFUNDED`.
- `GET /api/v1/payments/{id}` devolve um pagamento do chamador. Um revisor pode ler qualquer pagamento.

Estados: `CREATED`, `AUTH_PENDING`, `AUTHORIZED`, `CAPTURED`, `DECLINED`, `UNKNOWN`, `REFUNDED`.

Captura antes da autorização é rejeitada. Um reembolso não pode exceder o valor capturado. A moeda deve ser `USD`. Os valores vão de 1 a 1.000.000 unidades menores. O dono vem do principal autenticado. Pagamento alheio devolve `404`.

O provedor falso grava autorização, captura e reembolso por uma chave estável de operação. Um timeout depois do aceite do provedor vira `UNKNOWN`. O serviço não repete essa operação às cegas. A reconciliação consulta o status do provedor e aplica o resultado uma vez.

`POST /api/v1/webhooks/provider` é autenticado com HMAC-SHA256 sobre `timestamp.body`. Os cabeçalhos são `X-Webhook-Timestamp` e `X-Webhook-Signature`. O segredo vem de `PAYMENT_WEBHOOK_SECRET`. A comparação é em tempo constante. Timestamps fora de cinco minutos são rejeitados. IDs de callback duplicados não aplicam duas vezes. Um callback fora de ordem é ignorado quando o estado atual não o aceita.

Rotas do revisor: `POST /api/v1/ops/payments/{id}/reconcile`, `GET /api/v1/ops/reconciliation` e `GET /api/v1/ops/diagnostics`. Depois de três tentativas de reconciliação sem resolução, o pagamento fica marcado para revisão manual.

Cada mudança de estado grava uma linha de outbox na mesma transação. A entrega é at-least-once. A inbox faz dedup pelo ID do evento.

PCI, dados de portador de cartão e licenciamento regulatório são não-objetivos. Este módulo não é aconselhamento de conformidade.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/payment-orchestration
export POSTGRES_HOST_PORT=5441
export KAFKA_HOST_PORT=9092
docker compose up -d
export POSTGRES_PORT=5441
export POSTGRES_PASSWORD=payments-local-only
export PAYMENT_MERCHANT_A_PASSWORD=replace-local-merchant-a
export PAYMENT_MERCHANT_B_PASSWORD=replace-local-merchant-b
export PAYMENT_REVIEWER_PASSWORD=replace-local-reviewer
export PAYMENT_WEBHOOK_SECRET=replace-local-webhook-secret
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8091`. Ele recusa iniciar se uma senha sintética ou o segredo do webhook estiver em branco. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usou 5441.

Saúde: `GET /actuator/health`. A prontidão verifica o banco.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u merchant-a:replace-local-merchant-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-payment-1' \
  -d '{"currency":"USD","amountMinor":1000}' \
  http://127.0.0.1:8091/api/v1/payments
```

Repita a mesma chave para reproduzir a resposta armazenada. Depois capture e reembolse:

```bash
curl -sS -u merchant-a:replace-local-merchant-a \
  -H 'Idempotency-Key: smoke-capture-1' \
  -X POST http://127.0.0.1:8091/api/v1/payments/{id}/capture

curl -sS -u merchant-a:replace-local-merchant-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-refund-1' \
  -d '{"amountMinor":400}' \
  http://127.0.0.1:8091/api/v1/payments/{id}/refund
```

Relatório de reconciliação do revisor:

```bash
curl -sS -u reviewer:replace-local-reviewer \
  http://127.0.0.1:8091/api/v1/ops/reconciliation
```

## Drill de falha

Pause o Kafka depois que o Compose estiver saudável. O create ainda confirma `AUTHORIZED` e uma linha de outbox. Depois do unpause, o relay alcança. Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f case-studies/payment-orchestration/pom.xml -B verify
./mvnw -f case-studies/payment-orchestration/pom.xml -B verify -Pintegration
```

Os testes de integração sobem containers reais de PostgreSQL 18.7 e Kafka 4.4.0. Eles não mockam o banco nem o broker. O provedor de pagamento é um falso determinístico. A contagem de efeitos do provedor falso não é validação de um processador real.

## Premissas, SLO e limites

Estes números são premissas hipotéticas de estudo, não medições:

- 10 creates de pagamento por segundo no pico
- p99 de create abaixo de 250 ms em um processo local
- reconciliação de um pagamento `UNKNOWN` abaixo de 2 segundos quando o provedor falso está saudável
- um PostgreSQL, um broker Kafka, um processo de aplicação

Limites:

- Somente provedor falso. Sem rede de cartões.
- Somente USD sintético.
- Reembolsos parciais são limitados pelo capturado menos o já reembolsado.
- Checagem Java 25 do módulo NOT RUN. CI externo NOT RUN. Build da imagem Docker NOT RUN.

## Diagramas

```mermaid
flowchart LR
  Merchant -->|HTTP basic| API[API de pagamento]
  ProviderSim[Webhook assinado] --> API
  API --> PG[(PostgreSQL pagamentos, tentativas, outbox, inbox)]
  API --> Fake[Provedor falso]
  Relay[Relay do outbox] --> Kafka[Kafka payment.events]
  Kafka --> Inbox[Inbox]
```

```mermaid
sequenceDiagram
  participant Merchant
  participant API
  participant PG as PostgreSQL
  participant Fake as Provedor falso
  Merchant->>API: POST /api/v1/payments
  API->>PG: AUTH_PENDING mais outbox
  API->>Fake: authorize
  Fake-->>API: AUTHORIZED
  API->>PG: AUTHORIZED mais outbox
  API-->>Merchant: 201 AUTHORIZED
```

```mermaid
sequenceDiagram
  participant API
  participant Fake as Provedor falso
  participant Reviewer
  API->>Fake: authorize
  Fake-->>API: timeout depois do aceite
  API->>API: UNKNOWN
  Reviewer->>Fake: consulta de status
  Reviewer->>API: reconcilia uma vez
  API->>API: AUTHORIZED
```
