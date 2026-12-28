# Mensagens privadas

Estudo de caso canônico de conversas autenticadas entre duas pessoas. Capítulos: 41 primeiro, depois 5, 21, 22 e 33. Os laboratórios L10 e L11 são modelos educacionais. Eles não provam as restrições PostgreSQL, o histórico keyset, o relay Kafka nem a inbox do consumidor deste serviço.

English: [README.md](README.md)

Este módulo não oferece criptografia de ponta a ponta. Os corpos das mensagens ficam no PostgreSQL em texto claro. Uma implantação real terminaria TLS na borda. As notas de privacidade estão em [docs/privacy-threat-model.md](docs/privacy-threat-model.md).

## O que faz

- `POST /api/v1/conversations` cria ou devolve a conversa do chamador com `peerId`. O mesmo par é idempotente. A resposta é `201`.
- `POST /api/v1/conversations/{id}/messages` persiste uma mensagem com `clientMessageId` e `text`. A resposta é `201` e `PERSISTED`.
- `GET /api/v1/conversations/{id}/messages?before=&limit=` devolve o histórico do mais novo para o mais antigo. `before` é um cursor de sequência, nunca um offset. `nextBefore` é a última sequência da página quando ainda há linhas.
- `POST /api/v1/conversations/{id}/read-receipt` avança a marca d'água de leitura do chamador. Uma sequência menor não regride a marca.

O HTTP Basic usa os clientes sintéticos `client-a`, `client-b` e `client-c`. Toda chamada de conversa confere a participação. Um não membro, ou um id desconhecido, recebe `404` e `Conversation not found`.

O texto tem 1–2000 caracteres. `clientMessageId` tem 8–64 caracteres de `[A-Za-z0-9._-]`. A chave única é `(conversa, remetente, clientMessageId)`. Um retry com o mesmo texto devolve a mensagem original. Um retry com texto diferente devolve `409`.

Os números de sequência crescem por conversa. A alocação faz `SELECT ... FOR UPDATE` na linha da conversa e grava a mensagem e o outbox na mesma transação. Envios em uma conversa quente serializam nessa linha.

O histórico usa paginação keyset: `sequence < before`, ordenado por `sequence DESC`. Sequências já alocadas não se movem. Um insert mais novo pode aparecer numa primeira página nova. Percorrer páginas mais antigas com o cursor devolvido não pula nem duplica as sequências já alocadas.

Estados de entrega:

| Estado | Significado |
| --- | --- |
| `PERSISTED` | A mensagem e o outbox foram confirmados. O par ainda não foi marcado como entregue |
| `DELIVERED` | A projeção Kafka aplicou `message.persisted` |
| `READ` | A marca d'água de leitura do par é pelo menos esta sequência |

`201` significa aceito e persistido. Não significa entregue nem lido.

Os logs registram id da conversa, id da mensagem e sequência. Eles não registram o texto. As métricas usam `messaging_operations` somente com `action` e `outcome`.

A retenção está documentada como 30 dias em `app.retention-days`. Este módulo não executa uma limpeza automática.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/private-messaging
export POSTGRES_HOST_PORT=5436
export KAFKA_HOST_PORT=9093
docker compose up -d
export POSTGRES_PORT=5436
export POSTGRES_PASSWORD=messaging-local-only
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9093
export MESSAGING_CLIENT_A_PASSWORD=replace-local-client-a
export MESSAGING_CLIENT_B_PASSWORD=replace-local-client-b
export MESSAGING_CLIENT_C_PASSWORD=replace-local-client-c
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8086`. Ele recusa iniciar se uma senha sintética estiver em branco. O Compose publica PostgreSQL e Kafka somente em loopback. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usou 5436. A porta Kafka 9093 evitou conflito com outros brokers locais.

Saúde: `GET /actuator/health`. A prontidão verifica o banco.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -d '{"peerId":"client-b"}' \
  http://127.0.0.1:8086/api/v1/conversations

curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -d '{"clientMessageId":"client-msg-1","text":"hello from a"}' \
  http://127.0.0.1:8086/api/v1/conversations/$CONVERSATION_ID/messages

curl -sS -u client-b:replace-local-client-b \
  "http://127.0.0.1:8086/api/v1/conversations/$CONVERSATION_ID/messages?limit=20"

curl -sS -u client-b:replace-local-client-b \
  -H 'Content-Type: application/json' \
  -d '{"sequence":1}' \
  http://127.0.0.1:8086/api/v1/conversations/$CONVERSATION_ID/read-receipt
```

Um histórico ou envio de `client-c` nessa conversa devolve `404`.

## Contexto

```mermaid
flowchart LR
  Client --> API[Mensagens em loopback]
  API --> PG[(PostgreSQL)]
  API --> Relay[Relay do outbox]
  Relay --> Kafka[(Kafka)]
  Kafka --> Projection[Projeção de entrega]
  Projection --> PG
```

## Persistir e depois projetar

```mermaid
sequenceDiagram
  participant A as Cliente A
  participant API as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  participant C as Projeção
  participant B as Cliente B
  A->>API: POST /conversations/{id}/messages
  API->>P: trava a conversa, grava mensagem e outbox
  API-->>A: 201 PERSISTED
  R->>K: publica message.persisted key=conversationId
  K->>C: consome com dedup na inbox
  C->>P: delivery_projection
  B->>API: GET histórico
  API-->>B: DELIVERED
  B->>API: POST read-receipt
  API->>P: marca d'água monotônica
```

## Contrato de evento

Tópico `messaging.events`. A chave de partição é o id da conversa. Versão de schema 1. A ordem vale por conversa, não no tópico inteiro. O payload omite o texto da mensagem.

| Campo | Significado |
| --- | --- |
| `eventId` | UUID estável gerado com a linha do outbox |
| `eventType` | `message.persisted` |
| `eventVersion` | `1` |
| `occurredAt` | Instante UTC |
| `correlationId` | ID de correlação do pedido |
| `conversationId` | UUID da conversa |
| `messageId` | UUID da mensagem |
| `sequence` | Sequência por conversa |
| `senderId` | Remetente sintético |

O relay publica pelo menos uma vez. A inbox do consumidor com `event_id` único e `ON CONFLICT DO NOTHING` na projeção tornam um replay um no-op. O reconhecimento do Kafka não é um commit cruzado com o PostgreSQL.

## Premissas

Estes números são premissas hipotéticas de estudo. Não são medições.

| Item | Premissa |
| --- | --- |
| Tamanho da conversa | Somente dois membros |
| Texto | No máximo 2000 caracteres |
| Página de histórico | Padrão 20, máximo 50 |
| Retenção | 30 dias documentados; limpeza não implementada |
| SLO local | Um persist em loopback completa contra um PostgreSQL local. A projeção de entrega é assíncrona |
| Kafka | Um broker local. Timeout de publicação 5 segundos |
| Custo | Um PostgreSQL local e um Kafka local. Nenhuma conta de nuvem é estimada |

## Trade-offs

Veja [docs/adr-0001-sequence-and-delivery.md](docs/adr-0001-sequence-and-delivery.md).

## Limites

- Um processo, um PostgreSQL, um broker Kafka.
- Somente REST. WebSocket e SSE não estão implementados.
- Sem criptografia de ponta a ponta. Os corpos ficam em texto claro.
- Sem limpeza automática de retenção.
- Envios em conversa quente serializam em um lock de linha.
- Sem garantia de produção.

## Drill de falha

[docs/failure-drill.md](docs/failure-drill.md)

## Runbook de recuperação

1. Se o Kafka estiver fora, os envios ainda confirmam com linhas de outbox não publicadas e permanecem `PERSISTED`.
2. Restaure o Kafka.
3. O relay republica as linhas não publicadas. A inbox ignora um `eventId` repetido.
4. O histórico então mostra `DELIVERED` depois que a projeção aplica.

## Testes

```bash
./mvnw -f case-studies/private-messaging/pom.xml -B verify
./mvnw -f case-studies/private-messaging/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7 e Kafka 4.4.0 com Testcontainers.
