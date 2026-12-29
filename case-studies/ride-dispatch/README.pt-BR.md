# Despacho de corridas

Estudo de caso canônico de uma simulação fictícia de despacho. Capítulos: 50 principal, depois 10, 12, 17 e 32. Os laboratórios L05, L08 e L12 são modelos educacionais. Eles não comprovam o fencing da oferta, o bulkhead de busca, a sequência de localização, a atribuição no PostgreSQL nem o índice geoespacial no Redis deste serviço.

English: [README.md](README.md)

Este é um módulo local de estudo. Coordenadas, passageiros e motoristas são sintéticos. Não há mapa, cobrança, rastreamento real nem API externa de corridas.

## O que faz

- `POST /api/v1/drivers/me/location` grava a coordenada do motorista. A sequência precisa crescer. Uma atualização atrasada ou duplicada retorna `200` com `accepted: false`.
- `POST /rides` cria um ponto de embarque sintético. `Idempotency-Key` é obrigatório. O serviço oferece o motorista disponível fresco mais próximo dentro do raio.
- `GET /rides/{id}` devolve a corrida ao passageiro dono, ao motorista ofertado ou atribuído, ou ao operador. Qualquer outro recebe `404`. O corpo não inclui coordenadas precisas do motorista.
- `POST /rides/{id}/accept` atribui o motorista ofertado. Uma oferta expirada retorna `409`.
- `POST /rides/{id}/cancel` cancela uma corrida não terminal para o passageiro ou o motorista ofertado ou atribuído.
- `POST /rides/{id}/complete` conclui uma corrida atribuída.
- `GET /api/v1/drivers/me/offers` devolve somente a oferta viva do chamador.
- Rotas de operador: `POST /api/v1/ops/cleanup`, `POST /api/v1/ops/rebuild-index`, `GET /api/v1/ops/diagnostics`.

Estados: `REQUESTED`, `OFFERED`, `ASSIGNED`, `COMPLETED`, `CANCELLED`, `EXPIRED`. As transições permitidas são `REQUESTED→OFFERED|CANCELLED|EXPIRED`, `OFFERED→ASSIGNED|REQUESTED|CANCELLED|EXPIRED` e `ASSIGNED→COMPLETED|CANCELLED`.

Usuários: `rider-a`, `rider-b`, `driver-a`, `driver-b`, `driver-c`, `operator`.

As coordenadas precisam estar na região sintética `|lat| ≤ 1` e `|lon| ≤ 1`. A distância usa Haversine determinístico com raio da Terra 6.371.000 m. O raio padrão é 2.000 m com tolerância de 0,5 m. Os candidatos ordenam por distância e depois pelo id do motorista.

O PostgreSQL é a verdade da atribuição. Índices parciais únicos permitem uma corrida `OFFERED` e uma `ASSIGNED` por motorista. A geração da oferta é o token de fencing. O GEO do Redis é um índice derivado de disponibilidade. O TTL da localização é 30 segundos. O TTL da oferta é 15 segundos. O TTL do pedido é 60 segundos. O `Clock` injetado decide a expiração.

Se o Redis estiver indisponível, a busca próxima usa uma varredura SQL limitada das linhas frescas de `driver_locations`. A reconstrução copia localizações `AVAILABLE` frescas do SQL de volta ao Redis. Veja [docs/adr-0001-sql-truth-redis-geo.md](docs/adr-0001-sql-truth-redis-geo.md).

Notas de corrida:

- Duas criações podem ver o mesmo motorista próximo. Os locks da linha do motorista e o índice único da oferta mantêm uma oferta.
- O Redis pode atrasar em relação ao SQL depois de uma localização ou de uma oferta. A busca reconfere status, TTL e raio Haversine no SQL antes de ofertar.
- Uma oferta expirada pode continuar `OFFERED` até a limpeza. O aceite confere o lease com o relógio injetado e recusa.

Este módulo não tem tópico Kafka. A API HTTP é o contrato.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/ride-dispatch
export POSTGRES_HOST_PORT=5444
export REDIS_HOST_PORT=6380
docker compose up -d
export POSTGRES_PORT=5444
export POSTGRES_PASSWORD=dispatch-local-only
export REDIS_PORT=6380
export DISPATCH_RIDER_A_PASSWORD=replace-local-rider-a
export DISPATCH_RIDER_B_PASSWORD=replace-local-rider-b
export DISPATCH_DRIVER_A_PASSWORD=replace-local-driver-a
export DISPATCH_DRIVER_B_PASSWORD=replace-local-driver-b
export DISPATCH_DRIVER_C_PASSWORD=replace-local-driver-c
export DISPATCH_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8094`. Ele recusa iniciar se uma senha sintética estiver em branco. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usa 5444. O Redis do smoke usa 6380.

Saúde: `GET /actuator/health`. A prontidão verifica o banco. O Redis é opcional na prontidão porque a busca próxima pode recorrer ao PostgreSQL.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u driver-a:replace-local-driver-a \
  -H 'Content-Type: application/json' \
  -d '{"latitude":0.0,"longitude":0.0,"sequence":1,"recordedAt":"2026-12-29T18:00:00Z"}' \
  http://127.0.0.1:8094/api/v1/drivers/me/location

curl -sS -u rider-a:replace-local-rider-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-ride-1' \
  -d '{"pickupLatitude":0.0,"pickupLongitude":0.0}' \
  http://127.0.0.1:8094/api/v1/rides

curl -sS -u driver-a:replace-local-driver-a \
  -H 'Idempotency-Key: smoke-accept-1' \
  -X POST \
  http://127.0.0.1:8094/api/v1/rides/{rideId}/accept
```

Um segundo passageiro não deve ler a corrida do primeiro:

```bash
curl -sS -u rider-b:replace-local-rider-b \
  http://127.0.0.1:8094/api/v1/rides/{rideId}
```

Use um `recordedAt` UTC atual. Um timestamp mais de 5 segundos no futuro é rejeitado.

## Drill de falha

Pare o Redis depois que o Compose estiver saudável. A criação ainda oferece um motorista próximo pelo fallback SQL limitado. A reconstrução então retorna `503`. Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f case-studies/ride-dispatch/pom.xml -B verify
./mvnw -f case-studies/ride-dispatch/pom.xml -B verify -Pintegration
```

Os testes de integração sobem contêineres reais de PostgreSQL 18.7 e Redis 8.10.5. Eles não simulam o banco nem o índice geoespacial.

## Premissas, SLO e limites

Estes números são premissas hipotéticas de estudo, não medições:

- 20 atualizações de localização por segundo no pico
- p99 de criação de corrida abaixo de 200 ms em um processo local
- um PostgreSQL, um Redis, um processo de aplicação
- três motoristas sintéticos, raio de 2.000 m

Limites:

- Coordenadas sintéticas em uma caixa de estudo de 1 grau. Sem mapas nem GPS ao vivo.
- O GEO do Redis é derivado. O SQL continua a verdade da atribuição.
- O fallback SQL varre no máximo 50 localizações frescas.
- Checagem Java 25 do módulo NOT RUN. CI externo NOT RUN. Build da imagem Docker NOT RUN.

## Diagramas

```mermaid
flowchart LR
  Rider -->|HTTP basic| API[Dispatch API]
  Driver -->|HTTP basic| API
  Operator -->|HTTP basic| API
  API --> PG[(PostgreSQL assignment truth)]
  API --> Redis[(Redis GEO availability)]
```

```mermaid
sequenceDiagram
  participant Driver
  participant Rider
  participant API
  participant PG as PostgreSQL
  participant R as Redis GEO
  Driver->>API: POST /api/v1/drivers/me/location
  API->>PG: accept sequence and store location
  API->>R: GEOADD if AVAILABLE and fresh
  Rider->>API: POST /api/v1/rides
  API->>R: GEOSEARCH radius
  API->>PG: lock driver, offer, unique indexes
  API-->>Rider: 201 OFFERED
  Driver->>API: POST /rides/{id}/accept
  API->>PG: lease check and assign
  API-->>Driver: 200 ASSIGNED
```

## Script de carga

[scripts/load-dispatch.sh](scripts/load-dispatch.sh) registra um tempo local decorrido. Não é uma afirmação de capacidade.
