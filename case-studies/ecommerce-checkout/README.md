# E-commerce checkout

Canonical case study for a synthetic checkout workflow. Chapters: 45 primary, then 20, 23, and 24. Labs L06, L09, and L10 are educational models. They do not prove this service's saga, PostgreSQL schemas, Kafka relay, or fake payment provider.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a modular monolith. Catalog prices, inventory, and payments are synthetic. No real money moves.

## What it does

- `POST /api/v1/checkouts` creates a checkout. `Idempotency-Key` is required. Prices come from the server catalog in USD minor units.
- `GET /api/v1/checkouts/{id}` returns a checkout owned by the caller.
- `POST /api/v1/checkouts/{id}/cancel` cancels a checkout that has not completed.

A client-supplied `clientTotalMinor` that does not match the catalog is rejected. Quantity is 1 to 20. The owner comes from the authenticated principal. A foreign checkout returns `404`.

States: `NEW`, `RESERVING`, `RESERVED`, `PAYMENT_PENDING`, `COMPLETED`, `COMPENSATING`, `CANCELLED`, `FAILED`, `RECONCILIATION_REQUIRED`.

The orchestrator reserves inventory, charges the fake provider, and compensates by releasing inventory. Charge and reserve use stable step IDs. A timeout after the fake provider accepts becomes `RECONCILIATION_REQUIRED`. The service does not mark that checkout paid and does not void it automatically.

Operator routes: `GET /api/v1/ops/diagnostics` and `POST /api/v1/ops/checkouts/{id}/reconcile`. See [docs/reconciliation-runbook.md](docs/reconciliation-runbook.md).

Each checkout state change writes an outbox row in the same transaction. Delivery is at-least-once. The inbox deduplicates by event ID.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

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

The process binds to `127.0.0.1:8090`. It refuses to start if a synthetic password is blank. Host port 5432 was already in use on the verification machine, so the smoke used 5440.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u buyer-a:replace-local-buyer-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-checkout-1' \
  -d '{"lines":[{"sku":"sku-pen","quantity":1}],"clientTotalMinor":250}' \
  http://127.0.0.1:8090/api/v1/checkouts
```

Retry the same key to replay the stored response. Then poll `GET /api/v1/checkouts/{id}` until `COMPLETED`.

Tampered total:

```bash
curl -sS -u buyer-a:replace-local-buyer-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-tamper-1' \
  -d '{"lines":[{"sku":"sku-pen","quantity":1}],"clientTotalMinor":1}' \
  http://127.0.0.1:8090/api/v1/checkouts
```

## Failure drill

Pause Kafka after Compose is healthy. Create still commits `NEW` and an outbox row. After unpause, the relay catches up. See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify
./mvnw -f case-studies/ecommerce-checkout/pom.xml -B verify -Pintegration
```

Integration tests start real PostgreSQL 18.7 and Kafka 4.4.0 containers. They do not mock the database or the broker. The payment provider is a deterministic fake.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 10 checkout creates per second at peak
- create p99 under 200 ms on one local process
- saga completion under 2 seconds when Kafka and PostgreSQL are healthy
- one PostgreSQL, one Kafka broker, one application process

Limits:

- Fake payment provider only. No card network.
- Capture is irreversible except through the operator runbook.
- One catalog, three synthetic SKUs.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Buyer -->|HTTP basic| API[Checkout API]
  API --> PG[(PostgreSQL checkout, inventory, payment)]
  API --> Outbox[Outbox]
  Relay[Outbox relay] --> Kafka[Kafka checkout.events]
  Kafka --> Inbox[Inbox and orchestrator]
  Inbox --> Inventory[Inventory schema]
  Inbox --> Payment[Fake payment schema]
```

```mermaid
sequenceDiagram
  participant Buyer
  participant API
  participant PG as PostgreSQL
  participant Kafka
  participant Saga
  Buyer->>API: POST /api/v1/checkouts
  API->>PG: NEW plus outbox
  API-->>Buyer: 201 NEW
  API->>Kafka: checkout.accepted
  Kafka->>Saga: inbox apply
  Saga->>PG: reserve inventory
  Saga->>PG: fake charge
  Saga->>PG: COMPLETED plus outbox
```

```mermaid
sequenceDiagram
  participant Saga
  participant Pay as Fake payment
  participant Ops as Operator
  Saga->>Pay: charge
  Pay-->>Saga: timeout after accept
  Saga->>Saga: RECONCILIATION_REQUIRED
  Ops->>Pay: lookup
  Ops->>Saga: MARK_PAID or VOID_AND_RELEASE
```
