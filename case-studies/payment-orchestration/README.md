# Payment orchestration

Canonical case study for a synthetic payment workflow. Chapters: 47 primary, then 5, 22, 23, and 24. Labs L06, L09, and L10 are educational models. They do not prove this service's PostgreSQL schemas, Kafka relay, fake provider, or signed webhook.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a modular monolith. Amounts are synthetic USD minor units. There are no card numbers, payment rails, or PCI claims.

## What it does

- `POST /api/v1/payments` authorizes a payment. `Idempotency-Key` is required.
- `POST /api/v1/payments/{id}/capture` captures an `AUTHORIZED` payment.
- `POST /api/v1/payments/{id}/refund` refunds a bounded amount from a `CAPTURED` payment. Partial refunds stay `CAPTURED` until the captured amount is fully refunded, then the payment becomes `REFUNDED`.
- `GET /api/v1/payments/{id}` returns a payment owned by the caller. A reviewer may read any payment.

States: `CREATED`, `AUTH_PENDING`, `AUTHORIZED`, `CAPTURED`, `DECLINED`, `UNKNOWN`, `REFUNDED`.

Capture before authorization is rejected. A refund cannot exceed the captured amount. Currency must be `USD`. Amounts are 1 to 1,000,000 minor units. The owner comes from the authenticated principal. A foreign payment returns `404`.

The fake provider records authorize, capture, and refund by a stable operation key. A timeout after the provider accepts becomes `UNKNOWN`. The service does not retry that operation blindly. Reconciliation looks up provider status and applies the result once.

`POST /api/v1/webhooks/provider` is authenticated with HMAC-SHA256 over `timestamp.body`. Headers are `X-Webhook-Timestamp` and `X-Webhook-Signature`. The secret comes from `PAYMENT_WEBHOOK_SECRET`. Comparison is constant-time. Timestamps outside five minutes are rejected. Duplicate callback IDs do not apply twice. A reordered callback is ignored when the current state cannot accept it.

Reviewer routes: `POST /api/v1/ops/payments/{id}/reconcile`, `GET /api/v1/ops/reconciliation`, and `GET /api/v1/ops/diagnostics`. After three unresolved reconcile attempts the payment is marked for manual review.

Each payment state change writes an outbox row in the same transaction. Delivery is at-least-once. The inbox deduplicates by event ID.

PCI, cardholder data, and regulatory licensing are non-goals. This module is not compliance advice.

## Startup

Java 21, Docker, and the repository Maven Wrapper.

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

The process binds to `127.0.0.1:8091`. It refuses to start if a synthetic password or webhook secret is blank. Host port 5432 was already in use on the verification machine, so the smoke used 5441.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u merchant-a:replace-local-merchant-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-payment-1' \
  -d '{"currency":"USD","amountMinor":1000}' \
  http://127.0.0.1:8091/api/v1/payments
```

Retry the same key to replay the stored response. Then capture and refund:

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

Reviewer reconciliation report:

```bash
curl -sS -u reviewer:replace-local-reviewer \
  http://127.0.0.1:8091/api/v1/ops/reconciliation
```

## Failure drill

Pause Kafka after Compose is healthy. Create still commits `AUTHORIZED` and an outbox row. After unpause, the relay catches up. See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f case-studies/payment-orchestration/pom.xml -B verify
./mvnw -f case-studies/payment-orchestration/pom.xml -B verify -Pintegration
```

Integration tests start real PostgreSQL 18.7 and Kafka 4.4.0 containers. They do not mock the database or the broker. The payment provider is a deterministic fake. Fake provider effect counts are not real processor validation.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 10 payment creates per second at peak
- create p99 under 250 ms on one local process
- reconcile of an `UNKNOWN` payment under 2 seconds when the fake provider is healthy
- one PostgreSQL, one Kafka broker, one application process

Limits:

- Fake provider only. No card network.
- Synthetic USD only.
- Partial refunds are bounded by captured minus already refunded.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Merchant -->|HTTP basic| API[Payment API]
  ProviderSim[Signed webhook] --> API
  API --> PG[(PostgreSQL payments, attempts, outbox, inbox)]
  API --> Fake[Fake provider]
  Relay[Outbox relay] --> Kafka[Kafka payment.events]
  Kafka --> Inbox[Inbox]
```

```mermaid
sequenceDiagram
  participant Merchant
  participant API
  participant PG as PostgreSQL
  participant Fake as Fake provider
  Merchant->>API: POST /api/v1/payments
  API->>PG: AUTH_PENDING plus outbox
  API->>Fake: authorize
  Fake-->>API: AUTHORIZED
  API->>PG: AUTHORIZED plus outbox
  API-->>Merchant: 201 AUTHORIZED
```

```mermaid
sequenceDiagram
  participant API
  participant Fake as Fake provider
  participant Reviewer
  API->>Fake: authorize
  Fake-->>API: timeout after accept
  API->>API: UNKNOWN
  Reviewer->>Fake: status lookup
  Reviewer->>API: reconcile once
  API->>API: AUTHORIZED
```
