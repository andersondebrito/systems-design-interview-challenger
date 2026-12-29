# Checkout de e-commerce

Estudo de caso canônico de um fluxo sintético de checkout. Capítulos: 45 primeiro, depois 20, 23 e 24. Os labs L06, L09 e L10 são modelos educacionais. Eles não provam a saga, os schemas PostgreSQL, o relay Kafka nem o provedor de pagamento falso deste serviço.

English: [README.md](README.md)

Este módulo é um monólito modular. Preços, estoque e pagamentos são sintéticos. Nenhum dinheiro real se move.

## O que faz

- `POST /api/v1/checkouts` cria um checkout. `Idempotency-Key` é obrigatório. Os preços vêm do catálogo do servidor em unidades menores de USD.
- `GET /api/v1/checkouts/{id}` devolve um checkout do chamador.
- `POST /api/v1/checkouts/{id}/cancel` cancela um checkout que ainda não concluiu.

Um `clientTotalMinor` diferente do catálogo é rejeitado. A quantidade vai de 1 a 20. O dono vem do principal autenticado. Checkout alheio devolve `404`.

Estados: `NEW`, `RESERVING`, `RESERVED`, `PAYMENT_PENDING`, `COMPLETED`, `COMPENSATING`, `CANCELLED`, `FAILED`, `RECONCILIATION_REQUIRED`.

O orquestrador reserva estoque, cobra o provedor falso e compensa liberando estoque. Cobrança e reserva usam IDs estáveis de passo. Um timeout depois do aceite do provedor falso vira `RECONCILIATION_REQUIRED`. O serviço não marca esse checkout como pago e não faz void automático.

Rotas de operador: `GET /api/v1/ops/diagnostics` e `POST /api/v1/ops/checkouts/{id}/reconcile`. Veja [docs/reconciliation-runbook.md](docs/reconciliation-runbook.md).

Cada mudança de estado grava uma linha de outbox na mesma transação. A entrega é at-least-once. A inbox faz dedup pelo ID do evento.

## Subida

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/ecommerce-checkout
export POSTGRES_HOST_PORT=5440
export KAFKA_HOST_PORT=9092
docker compose up -d
export POSTGRES_PORT=5440
export POSTGRES_PASSWORD=checkout-local-only
export CHECKOUT_BUYER_A_PASSWORD=replace-local-buyer-a
export CHECKOUT_BUYER_B_PASSWORD=replace-local-buyer-b
export CHECKOUT_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8090`. Ele recusa subir se uma senha sintética estiver em branco. A porta 5432 já estava em uso na máquina de verificação, então o smoke usou 5440.

Health: `GET /actuator/health`. A readiness verifica o banco.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u buyer-a:replace-local-buyer-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-checkout-1' \
  -d '{"lines":[{"sku":"sku-pen","quantity":1}],"clientTotalMinor":250}' \
  http://127.0.0.1:8090/api/v1/checkouts
```

Repita a mesma chave para reproduzir a resposta gravada. Depois consulte `GET /api/v1/checkouts/{id}` até `COMPLETED`.

## Drill de falha

Pause o Kafka. O create ainda grava `NEW` e a linha de outbox. Depois do unpause, o relay alcança o atraso. Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify
./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7 e Kafka 4.4.0 reais. O provedor de pagamento é um fake determinístico.

## Premissas, SLO e limites

Estes números são premissas hipotéticas de estudo, não medições:

- 10 creates de checkout por segundo no pico
- p99 de create abaixo de 200 ms em um processo local
- conclusão da saga abaixo de 2 segundos com Kafka e PostgreSQL saudáveis
- um PostgreSQL, um broker Kafka, um processo

Limites: provedor falso, captura irreversível fora do runbook, três SKUs sintéticos. Java 25, CI externo e build da imagem Docker estão NOT RUN.

## Diagramas

Os diagramas Mermaid estão no README em inglês e descrevem o mesmo fluxo.
