# Feed de atividade social

Estudo de caso canônico de um grafo de follows e de um feed cronológico híbrido. Capítulos: 42 primeiro, depois 10, 16, 17 e 22. Os laboratórios L02, L10 e L11 são modelos educacionais. Eles não provam a inbox PostgreSQL, o fan-out Kafka, o cache Redis da primeira página nem o cursor keyset deste serviço.

English: [README.md](README.md)

Este módulo é cronológico. Não há recomendador e não há coleta de outros serviços.

## O que faz

- `POST /api/v1/follows/{userId}` segue um usuário. Follows repetidos são idempotentes.
- `DELETE /api/v1/follows/{userId}` deixa de seguir.
- `POST /api/v1/posts` cria um post. `Idempotency-Key` é obrigatório.
- `DELETE /api/v1/posts/{id}` apaga um post do chamador. Um post alheio ou ausente devolve `404`.
- `GET /api/v1/feed?cursor=&limit=` devolve o feed do chamador. O cursor codifica `createdAt` mais o id do post. É uma posição, não uma afirmação de autorização.

Rotas de apoio: `POST/DELETE /api/v1/blocks/{userId}` e `POST /api/v1/me/visibility`.

Política de visibilidade:

- O feed mostra posts de contas que o chamador segue, mais os posts do próprio chamador.
- Uma conta `PRIVATE` é visível somente para seguidores e para o dono.
- Um post `FOLLOWERS` é visível somente para seguidores e para o dono.
- Um bloqueio em qualquer direção esconde os posts.
- Delete, unfollow, bloqueio e privacidade são reconferidos na leitura, inclusive depois de um acerto de cache.

O texto tem 1–500 caracteres. O limite da página é 1–50, padrão 20.

Autores comuns usam fan-out na escrita. Quando a contagem de seguidores atinge `app.fanout.celebrity-threshold`, posts novos usam fan-out na leitura. O leitor mescla linhas da inbox com posts puxados de celebridades, deduplica por id do post e ordena por `createdAt DESC, id DESC`.

Cada conta guarda `feed_version`. O cache Redis da primeira página é aceito somente quando a versão coincide. As chaves ficam limitadas a uma primeira página por usuário, com TTL. Falha do Redis cai no PostgreSQL.

O fan-out grava a inbox em lotes limitados. A chave única `(user_id, post_id)` torna um retry um no-op. A entrega Kafka é pelo menos uma vez. A inbox do consumidor com `event_id` único ignora um replay.

`201` na criação significa que o post e o outbox foram confirmados. O feed do seguidor é eventualmente consistente até o fan-out aplicar.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/social-activity-feed
export POSTGRES_HOST_PORT=5437
export REDIS_HOST_PORT=6380
export KAFKA_HOST_PORT=9094
docker compose up -d
export POSTGRES_PORT=5437
export POSTGRES_PASSWORD=feed-local-only
export REDIS_PORT=6380
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9094
export FEED_CLIENT_A_PASSWORD=replace-local-client-a
export FEED_CLIENT_B_PASSWORD=replace-local-client-b
export FEED_CLIENT_C_PASSWORD=replace-local-client-c
export FEED_CLIENT_D_PASSWORD=replace-local-client-d
export FEED_CELEBRITY_PASSWORD=replace-local-celebrity
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8087`. Ele recusa iniciar se uma senha sintética estiver em branco. O Compose publica PostgreSQL, Redis e Kafka somente em loopback. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usou 5437.

Saúde: `GET /actuator/health`. A prontidão verifica o banco. O Redis é opcional na prontidão porque o feed cai no PostgreSQL.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u client-b:replace-local-client-b -X POST \
  http://127.0.0.1:8087/api/v1/follows/client-a

curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-post-a1' \
  -d '{"text":"hello feed"}' \
  http://127.0.0.1:8087/api/v1/posts

curl -sS -u client-b:replace-local-client-b \
  "http://127.0.0.1:8087/api/v1/feed?limit=20"
```

## Contexto

```mermaid
flowchart LR
  Client --> API[API do feed em loopback]
  API --> PG[(PostgreSQL)]
  API --> Redis[(Redis da primeira página)]
  API --> Relay[Relay do outbox]
  Relay --> Kafka[(Kafka)]
  Kafka --> Fanout[Worker de fan-out]
  Fanout --> PG
```

## Publicar e depois ler

```mermaid
sequenceDiagram
  participant A as Autor
  participant API as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  participant F as Fan-out
  participant B as Seguidor
  A->>API: POST /api/v1/posts
  API->>P: grava post e outbox
  API-->>A: 201
  R->>K: publica post.created key=authorId
  K->>F: consome com dedup na inbox
  F->>P: lotes limitados da inbox ou marca PULL
  B->>API: GET /api/v1/feed
  API->>P: mescla inbox e pull, autoriza
  API-->>B: página cronológica
```

## Contrato de evento

Tópico `feed.events`. A chave de partição é o id do autor. Versão de schema 1. A ordem vale por autor, não no tópico inteiro.

| Campo | Significado |
| --- | --- |
| `eventId` | UUID estável gerado com a linha do outbox |
| `eventType` | `post.created` ou `post.deleted` |
| `eventVersion` | `1` |
| `occurredAt` | Instante UTC |
| `correlationId` | ID de correlação do pedido |
| `postId` | UUID do post |
| `authorId` | Autor sintético |
| `fanoutMode` | `PUSH` ou `PULL` |

## Reconstrução e indisponibilidade

Para reconstruir a projeção da inbox, apague `feed_inbox` e `fanout_jobs`, insira jobs `PENDING` para posts `PUSH` não apagados e execute o worker de fan-out. Posts `PULL` não precisam de linhas na inbox.

Se o Kafka estiver fora, as criações ainda confirmam e os feeds dos seguidores atrasam. Se o Redis estiver fora, as leituras usam o PostgreSQL. Se o PostgreSQL estiver fora, os pedidos falham.

## Premissas

Estes números são premissas hipotéticas de estudo. Não são medições.

| Item | Premissa |
| --- | --- |
| Limiar de celebridade | 8 seguidores no perfil padrão |
| Lote de fan-out | 10 seguidores por passo do job |
| Cache | Somente a primeira página, TTL 15 segundos |
| SLO local | Uma criação em loopback completa contra um PostgreSQL local. O fan-out é assíncrono |
| Custo | Um PostgreSQL, um Redis e um Kafka locais. Nenhuma conta de nuvem é estimada |

## Trade-offs

Veja [docs/adr-0001-hybrid-fanout.md](docs/adr-0001-hybrid-fanout.md).

## Limites

- Um processo e uma instância de cada dependência.
- Somente cronológico. Sem modelo de ranking.
- Sem garantia de produção.

## Drill de falha

[docs/failure-drill.md](docs/failure-drill.md)

## Script de carga

[scripts/load-feed.sh](scripts/load-feed.sh) registra um tempo local decorrido. Não é uma afirmação de capacidade.

## Testes

```bash
./mvnw -f case-studies/social-activity-feed/pom.xml -B verify
./mvnw -f case-studies/social-activity-feed/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7, Redis 8.10.5 e Kafka 4.4.0 com Testcontainers.
