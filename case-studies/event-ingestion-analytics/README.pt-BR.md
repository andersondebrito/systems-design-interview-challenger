# Ingestão de eventos e analytics

Estudo de caso canônico de uma API fictícia de ingestão e de um worker Kafka para PostgreSQL. Capítulos: 51 principal, depois 21, 22, 27 e 35. Os laboratórios L10 e L12 são modelos educacionais. Eles não comprovam o aceite durável, a restrição da inbox, o watermark da partição nem os agregados no PostgreSQL deste serviço.

English: [README.md](README.md)

Este é um módulo local de estudo. Eventos, inquilinos e usuários são sintéticos. Não há payload arbitrário, PII nem telemetria de produção.

## O que faz

- `POST /api/v1/events` aceita um evento ou um lote de no máximo 20. O status `202` só é devolvido depois que a linha aceita e a linha do outbox commitam no PostgreSQL.
- `GET /api/v1/metrics?from=&to=&bucket=&type=` devolve contagens de janelas tumbling no escopo do inquilino. A janela de consulta tem no máximo 24 horas. Somente o bucket `1m` é suportado.
- Rotas de operador: `POST /api/v1/ops/retention`, `POST /api/v1/ops/recompute`, `GET /api/v1/ops/diagnostics`.

Campos do evento: `eventId`, `eventType`, `occurredAt` e `tenant` opcional. Os tipos permitidos são `PAGE_VIEW`, `CLICK` e `PURCHASE`. Campos como `payload`, `email`, `userId` e `ip` são rejeitados.

Usuários: `producer-north`, `reader-north`, `producer-south`, `reader-south`, `operator`. O inquilino vem do cliente autenticado. Um tenant no corpo que não coincide retorna `403`. Um cabeçalho `X-Tenant-Id` é ignorado.

## Aceite durável e contrato Kafka

O aceite é durável quando o PostgreSQL commita `accepted_events` e `outbox`. A publicação no Kafka é assíncrona e at-least-once. O tópico `analytics.events` usa a versão de esquema `1` e chave = id do inquilino. O payload leva `eventId`, `eventVersion`, `tenantId`, `eventType`, `occurredAt` e `acceptedAt`.

O outbox não publicado tem teto de 1.000 linhas. Uma fila cheia retorna `503`. O corpo da requisição tem teto de 8 KB. `occurredAt` mais de 5 minutos no futuro, ou mais antigo que 7 dias, é rejeitado.

O consumidor usa acknowledgement manual e `enable-auto-commit=false`. Ele insere a linha da inbox e atualiza o agregado ou a quarentena de atraso na mesma transação SQL, e só então confirma. Nunca confirma o offset primeiro. Um event id duplicado é no-op. Um payload venenoso vai para `dead_letters` e depois é confirmado para a partição avançar.

Este módulo não afirma entrega exactly-once entre HTTP, Kafka e PostgreSQL.

## Janelas por tempo de evento

As janelas são tumbling de um minuto em UTC, semiabertas `[start, end)`. A lateness permitida é 2 minutos. Um evento é atrasado quando `watermark >= windowEnd + allowedLateness`. Eventos atrasados vão para `late_events` e são contados. Eles não atualizam agregados.

Os watermarks são locais à partição e persistidos em `partition_watermarks`. A chave do inquilino mantém um inquilino em uma partição. Um watermark global seria o mínimo entre partições; este estudo não calcula esse mínimo. Depois do restart, o watermark gravado da partição é reutilizado. Veja [docs/adr-0001-sql-inbox-event-time-windows.md](docs/adr-0001-sql-inbox-event-time-windows.md) e [docs/backfill-recompute.md](docs/backfill-recompute.md).

As métricas cobrem lag não publicado, eventos inválidos, duplicatas, atrasos e tempo de processamento. Os rótulos permanecem grossos. Tenant id e event id não são tags de métrica.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/event-ingestion-analytics
export POSTGRES_HOST_PORT=5445
export KAFKA_HOST_PORT=9096
docker compose up -d
export POSTGRES_PORT=5445
export POSTGRES_PASSWORD=analytics-local-only
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9096
export ANALYTICS_PRODUCER_NORTH_PASSWORD=replace-local-producer-north
export ANALYTICS_READER_NORTH_PASSWORD=replace-local-reader-north
export ANALYTICS_PRODUCER_SOUTH_PASSWORD=replace-local-producer-south
export ANALYTICS_READER_SOUTH_PASSWORD=replace-local-reader-south
export ANALYTICS_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8095`. Ele recusa iniciar se uma senha sintética estiver em branco. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usa 5445. O Kafka do smoke usa 9096.

Health: `GET /actuator/health`. A readiness verifica o banco.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u producer-north:replace-local-producer-north \
  -H 'Content-Type: application/json' \
  -d '{"eventId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa","eventType":"CLICK","occurredAt":"2026-12-29T18:00:00Z"}' \
  http://127.0.0.1:8095/api/v1/events

curl -sS -u reader-north:replace-local-reader-north \
  'http://127.0.0.1:8095/api/v1/metrics?from=2026-12-29T17:00:00Z&to=2026-12-29T19:00:00Z&bucket=1m&type=CLICK'
```

Use um `occurredAt` UTC atual dentro da retenção. Um leitor south não deve ver contagens north:

```bash
curl -sS -u reader-south:replace-local-reader-south \
  'http://127.0.0.1:8095/api/v1/metrics?from=2026-12-29T17:00:00Z&to=2026-12-29T19:00:00Z&bucket=1m'
```

## Drill de falha

Pare o Kafka depois que o Compose estiver saudável. O aceite ainda retorna `202`. O diagnóstico mostra lag não publicado. Depois que o Kafka volta, o relay publica e as métricas alcançam. Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B verify
./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7 e Kafka 4.4.0 reais. Eles não mockam o banco nem o broker.

Script de carga: `scripts/load-events.sh`. Ele registra tempo local decorrido e um retrato de lag. Esses números não são uma afirmação de throughput.

## Premissas, SLO e limites

Estes números são premissas hipotéticas de estudo, não medições:

- 50 eventos aceitos por segundo no pico
- p99 de aceite abaixo de 200 ms em um processo local
- lag de agregação abaixo de 5 segundos enquanto Kafka e PostgreSQL estão saudáveis
- um PostgreSQL, um broker Kafka, um processo de aplicação

Limites:

- Somente eventos sintéticos. Sem PII e sem payload livre.
- Watermarks locais à partição. Sem watermark global.
- Eventos atrasados são quarentenados, não aplicados.
- O recompute é limitado a 24 horas e 1.000 eventos aceitos.
- Checagem Java 25 do módulo NOT RUN. CI externo NOT RUN. Build da imagem Dockerfile NOT RUN.

## Diagramas

```mermaid
flowchart LR
  Producer -->|HTTP basic| API[API de ingestao]
  Reader -->|HTTP basic| API
  API --> PG[(PostgreSQL aceite, inbox, agregados)]
  API --> Outbox[Relay do outbox]
  Outbox --> Kafka[Kafka analytics.events]
  Kafka --> Worker[Worker de agregacao]
  Worker --> PG
```

```mermaid
sequenceDiagram
  participant Producer
  participant API
  participant PG as PostgreSQL
  participant Relay
  participant Kafka
  participant Worker
  Producer->>API: POST /api/v1/events
  API->>PG: commit do evento aceito e do outbox
  API-->>Producer: 202
  Relay->>PG: reivindica nao publicados
  Relay->>Kafka: publica key=tenant
  Kafka->>Worker: entrega at least once
  Worker->>PG: inbox mais agregado ou quarentena
  Worker->>Kafka: ack depois do commit
```
