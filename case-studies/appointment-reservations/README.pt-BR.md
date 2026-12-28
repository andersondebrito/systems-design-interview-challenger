# Reservas de horário

Estudo de caso canônico para reter, confirmar e cancelar horários. Capítulos: 46 primeiro, depois 7, 14, 23 e 28. Os laboratórios L01, L05, L09 e L10 são modelos educacionais. Eles não provam as restrições PostgreSQL, o relay Kafka nem a inbox do consumidor deste serviço.

English: [README.md](README.md)

A receita Spring em quarentena em `labs/legacy/examples/spring-recipe/` foi revisada apenas como esboço. Ela não é código certificado e não é este módulo.

## O que faz

- `GET /api/v1/slots` lista o catálogo sintético e se cada horário está livre.
- `POST /api/v1/reservations` retém um horário. `Idempotency-Key` é obrigatório.
- `GET /api/v1/reservations/{id}` devolve uma reserva do chamador.
- `POST /api/v1/reservations/{id}/confirm` confirma uma retenção viva.
- `POST /api/v1/reservations/{id}/cancel` cancela uma retenção ou uma confirmação.

Os estados são `HELD`, `CONFIRMED`, `CANCELLED` e `EXPIRED`. Uma retenção expira após 120 segundos. O worker de expiração usa compare-and-set em `HELD`, então uma reserva confirmada permanece confirmada.

Existe uma retenção ou confirmação ativa por horário. O caminho de criação bloqueia a linha do horário e o índice único parcial `reservations_one_active_slot_uidx` rejeita uma segunda linha ativa.

A idempotência usa principal autenticado, ação e chave, mais um hash do payload. A mesma chave e o mesmo payload repetem o resultado gravado. A mesma chave com payload diferente devolve `409`.

A escrita da reserva e a linha de outbox confirmam juntas. O relay publica eventos Kafka com IDs estáveis. A entrega é at-least-once. A inbox do consumidor faz dedup na mesma transação da projeção. Um acknowledgement do Kafka não é um commit atômico entre PostgreSQL e Kafka.

## Subida

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/appointment-reservations
export POSTGRES_HOST_PORT=5433
docker compose up -d
export POSTGRES_PORT=5433
export POSTGRES_PASSWORD=reservations-local-only
export RESERVATION_CLIENT_A_PASSWORD=replace-local-client-a
export RESERVATION_CLIENT_B_PASSWORD=replace-local-client-b
../../mvnw -f pom.xml -B spring-boot:run
```

O processo faz bind em `127.0.0.1:8082`. Ele recusa subir se a senha de um cliente sintético estiver em branco. O Compose publica PostgreSQL e Kafka somente em loopback. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usou 5433.

Health: `GET /actuator/health`. A readiness verifica o banco.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u client-a:replace-local-client-a \
  http://127.0.0.1:8082/api/v1/slots

curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-hold-a1' \
  -d '{"slotId":"11111111-1111-1111-1111-111111111111"}' \
  http://127.0.0.1:8082/api/v1/reservations

curl -sS -u client-b:replace-local-client-b \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-hold-b1' \
  -d '{"slotId":"11111111-1111-1111-1111-111111111111"}' \
  http://127.0.0.1:8082/api/v1/reservations
```

Um smoke local em 2026-12-28 observou:

- retenção de `client-a` no horário `11111111-...` devolveu `201` e `HELD`
- replay da mesma chave devolveu `201` e `Idempotent-Replay: true`
- retenção de `client-b` no mesmo horário devolveu `409`
- retenção de `client-b` no horário `22222222-...` devolveu `201`
- confirmação da primeira reserva devolveu `CONFIRMED`

## Contexto

```mermaid
flowchart LR
  Client --> API[Reservas em loopback]
  API --> PG[(PostgreSQL)]
  API --> Relay[Relay do outbox]
  Relay --> Kafka[(Kafka)]
  Kafka --> Consumer[Inbox e projeção]
  Consumer --> PG
```

## Reter e confirmar

```mermaid
sequenceDiagram
  participant C as Cliente
  participant A as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  C->>A: POST /api/v1/reservations
  A->>P: bloqueia horário, insere HELD, insere outbox
  A-->>C: 201 HELD
  R->>P: lê outbox não publicado
  R->>K: publica reservation.held
  R->>P: marca publicado
  C->>A: POST /confirm
  A->>P: CAS de HELD para CONFIRMED e outbox
  A-->>C: 200 CONFIRMED
```

## Contrato de evento

Tópico `reservation.events`. A chave de partição é o ID do horário. Versão de schema 1.

| Campo | Significado |
| --- | --- |
| `eventId` | UUID estável gerado com a linha de outbox |
| `eventType` | `reservation.held`, `reservation.confirmed`, `reservation.cancelled`, `reservation.expired` |
| `eventVersion` | `1` |
| `occurredAt` | Instante UTC |
| `reservationId` | UUID da reserva |
| `slotId` | UUID do horário |
| `status` | Estado resultante da reserva |

## Premissas

Estes números são premissas hipotéticas de estudo. Eles não são medições.

| Item | Premissa |
| --- | --- |
| TTL da retenção | 120 segundos |
| Catálogo | Quatro horários sintéticos |
| SLO local | Uma retenção em loopback completa contra um PostgreSQL local. Sem alvo público de disponibilidade |
| Kafka | Um broker local. Timeout de publicação de 5 segundos |
| Custo | Um PostgreSQL local e um Kafka local. Nenhuma conta de nuvem é estimada |

## Trade-offs

Veja [docs/adr-0001-holds-and-outbox.md](docs/adr-0001-holds-and-outbox.md). O lock da linha do horário mais o índice único parcial serializa quem reserva o mesmo horário. Versionamento otimista sozinho ainda precisaria desse índice único.

## Limites

- Um processo, um PostgreSQL, um broker Kafka.
- Sem pagamento, lista de espera ou sincronização de calendário.
- A expiração é trabalho em lote limitado, não um timer por linha.
- Sem garantia de produção.

## Drill de falha

[docs/failure-drill.md](docs/failure-drill.md)

## Runbook de recuperação

1. Se o Kafka estiver fora, as retenções ainda confirmam com linhas de outbox não publicadas.
2. Restaure o Kafka.
3. O relay republica as linhas não publicadas. A inbox ignora um `eventId` repetido.
4. Se o relay publicar e cair antes de marcar a linha, a próxima passagem republica o mesmo ID de evento.

## Testes

```bash
./mvnw -f case-studies/appointment-reservations/pom.xml -B verify
./mvnw -f case-studies/appointment-reservations/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7 e Kafka 4.4.0 com Testcontainers.
