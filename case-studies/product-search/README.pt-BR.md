# Busca de produtos

Estudo de caso canônico de um catálogo de produtos com índice de busca derivado. Capítulos: 43 primeiro, depois 18, 19 e 22. Os laboratórios L02, L10 e L11 são modelos educacionais. Eles não provam o catálogo PostgreSQL, o outbox Kafka, a projeção OpenSearch nem o cursor PIT deste serviço.

English: [README.md](README.md)

O PostgreSQL é a fonte da verdade. O OpenSearch é uma projeção derivada. A busca é eventualmente consistente. Não há afirmação de consistência imediata.

## O que faz

- `POST /api/v1/products` cria um produto. `Idempotency-Key` é obrigatório. Somente um editor do tenant do chamador pode escrever.
- `PATCH /api/v1/products/{id}` atualiza um produto do tenant do chamador. Um produto alheio, ausente ou excluído devolve `404`.
- `DELETE /api/v1/products/{id}` marca um produto do tenant do chamador como excluído.
- `GET /api/v1/products/{id}` lê o catálogo e aplica a ACL.
- `GET /api/v1/search?q=&category=&cursor=&limit=` busca no índice derivado. A resposta inclui hits, o próximo cursor, contagens de faceta e a política de freshness.

Rotas de operador: `GET /api/v1/ops/diagnostics`, `POST /api/v1/ops/reindex`, `GET /api/v1/ops/dead-letters` e `POST /api/v1/ops/dead-letters/{eventId}/replay`.

ACL:

- O tenant vem da linha da conta autenticada. Um cabeçalho de tenant do cliente é ignorado.
- Produtos `PUBLIC` são legíveis por qualquer usuário autenticado.
- Produtos `TENANT` são legíveis somente pelo mesmo tenant.
- Produtos excluídos ficam ocultos.
- A busca filtra tenant e ACL no OpenSearch antes do ranking e depois confere o catálogo na leitura, para que uma revogação ou exclusão valha mesmo se o índice ainda estiver atrasado.

Limites da consulta: `q` tem no máximo 80 caracteres e rejeita `{`, `}` e `"`. O serviço monta a consulta OpenSearch. DSL bruto enviado pelo cliente não é aceito. O limite de página é 1–50, padrão 20. O cursor é uma codificação Base64 URL de `pitId|score|productId`. A ordenação é `_score desc, productId asc`. A paginação usa point-in-time mais `search_after`. O keep-alive do PIT é 1 minuto. Uma falha de cluster ou nó perde os dados do PIT, então o cliente precisa começar uma busca nova.

O mapping usa `product_text` (`standard` + `lowercase` + `asciifolding`) para nome e descrição, keywords para ids, SKU, categoria, tenant e visibilidade, um inteiro para preço e um long para versão.

As escritas confirmam a linha do produto e a linha do outbox na mesma transação. O relay publica `product.created`, `product.updated` e `product.deleted` com versão de schema 1, com chave do id do produto. A entrega Kafka é at-least-once. O indexador ignora versão atrasada, ignora versão duplicada e mantém um tombstone para que um evento antigo não ressuscite um documento excluído. Depois de 3 tentativas falhas o evento vai para dead letter.

Um reindex completo grava as linhas vivas do catálogo em um índice novo, troca o alias `products` e o catch-up aplica qualquer linha do catálogo cuja projeção esteja atrasada. Veja [docs/reindex-runbook.md](docs/reindex-runbook.md).

`201` na criação significa que o catálogo e o outbox foram confirmados. A busca pode atrasar até o indexador aplicar o evento.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/product-search
export POSTGRES_HOST_PORT=5438
export KAFKA_HOST_PORT=9095
export OPENSEARCH_HOST_PORT=9200
docker compose up -d
export POSTGRES_PORT=5438
export POSTGRES_PASSWORD=search-local-only
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9095
export OPENSEARCH_HOST=127.0.0.1
export OPENSEARCH_PORT=9200
export SEARCH_EDITOR_A_PASSWORD=replace-local-editor-a
export SEARCH_READER_A_PASSWORD=replace-local-reader-a
export SEARCH_EDITOR_B_PASSWORD=replace-local-editor-b
export SEARCH_READER_B_PASSWORD=replace-local-reader-b
export SEARCH_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8088`. Ele recusa iniciar se uma senha sintética estiver em branco. O Compose publica PostgreSQL, Kafka e OpenSearch somente em loopback. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usou 5438.

A segurança do OpenSearch fica desligada somente neste Compose local isolado (`DISABLE_SECURITY_PLUGIN=true`) e somente em loopback. Os watermarks de disco também ficam desligados somente nesse Compose, para que o disco compartilhado da VM do Docker não bloqueie o reindex local. Não copie essas configurações para um cluster compartilhado.

Saúde: `GET /actuator/health`. A readiness verifica o banco. A busca devolve `503` se o OpenSearch estiver fora. As escritas ainda confirmam.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u editor-a:replace-local-editor-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-notebook-1' \
  -d '{"sku":"SKU-NOTE","name":"Studio notebook","description":"lined notebook","category":"office","priceCents":499,"visibility":"PUBLIC"}' \
  http://127.0.0.1:8088/api/v1/products

curl -sS -u reader-a:replace-local-reader-a \
  "http://127.0.0.1:8088/api/v1/search?q=notebook&category=office&limit=10"

curl -sS -u operator:replace-local-operator \
  http://127.0.0.1:8088/api/v1/ops/diagnostics
```

Mais consultas: [docs/sample-queries.md](docs/sample-queries.md).

## Contexto

```mermaid
flowchart LR
  Client --> API[API de busca em loopback]
  API --> PG[(Catálogo PostgreSQL)]
  API --> Relay[Relay do outbox]
  Relay --> Kafka[(Kafka)]
  Kafka --> Indexer[Indexador]
  Indexer --> OS[(Alias OpenSearch products)]
  API --> OS
  API --> PG
```

## Escrita e depois busca

```mermaid
sequenceDiagram
  participant E as Editor
  participant API as API
  participant P as PostgreSQL
  participant R as Relay
  participant K as Kafka
  participant I as Indexador
  participant S as OpenSearch
  participant U as Leitor
  E->>API: POST /api/v1/products
  API->>P: insere produto e outbox
  API-->>E: 201
  R->>K: publica product.created key=productId
  K->>I: consome com dedup da inbox
  I->>S: upsert se a versão for mais nova
  U->>API: GET /api/v1/search?q=notebook
  API->>S: busca PIT com filtro de ACL
  API->>P: confere ACL do catálogo
  API-->>U: hits, cursor, facetas, freshness
```

## Contrato de evento

Tópico `product.events`. A chave de partição é o id do produto. Versão de schema 1. A ordenação é por produto, não no tópico inteiro.

| Campo | Significado |
| --- | --- |
| `eventId` | UUID estável gerado com a linha do outbox |
| `eventType` | `product.created`, `product.updated` ou `product.deleted` |
| `eventVersion` | `1` |
| `occurredAt` | Instante UTC |
| `correlationId` | ID de correlação do pedido |
| `productId` | UUID do produto |
| `tenantId` | Tenant dono |
| `productVersion` | Versão monotônica do catálogo |
| `tombstone` | `true` na exclusão |

## Reconstrução e queda

Se o Kafka cair, as criações ainda confirmam e a busca atrasa. Se o OpenSearch cair, as escritas ainda confirmam e a busca devolve `503`. Depois que o OpenSearch voltar, execute o runbook de reindex. Se o PostgreSQL cair, os pedidos falham.

Diagnóstico: `GET /api/v1/ops/diagnostics` informa linhas não publicadas do outbox, dead letters, versão do catálogo, versão indexada e se o OpenSearch responde ao ping.

## Premissas

Estes números são premissas hipotéticas de estudo. Não são medições.

| Item | Premissa |
| --- | --- |
| Tamanho da consulta | 80 caracteres |
| Tamanho da página | 1–50, padrão 20 |
| Keep-alive do PIT | 1 minuto |
| Retentativas do indexador | 3 tentativas, depois dead letter |
| SLO local | Uma criação em loopback completa contra um PostgreSQL local. A busca é assíncrona |
| Custo | Um PostgreSQL, um Kafka e um OpenSearch locais. Nenhuma conta de nuvem é estimada |

## Trade-offs

Veja [docs/adr-0001-db-fulltext-vs-opensearch.md](docs/adr-0001-db-fulltext-vs-opensearch.md).

## Limites

- Um processo e uma instância de cada dependência.
- OpenSearch de um nó com segurança desligada somente neste experimento local.
- Sem garantia de produção.
- Cursores PIT expiram e se perdem se o nó reiniciar.

## Drill de falha

[docs/failure-drill.md](docs/failure-drill.md)

## Script de carga

[scripts/load-search.sh](scripts/load-search.sh) registra um tempo local decorrido. Não é uma afirmação de capacidade.

## Testes

```bash
./mvnw -f case-studies/product-search/pom.xml -B verify
./mvnw -f case-studies/product-search/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7, Kafka 4.4.0 e OpenSearch 3.10.1 com Testcontainers. Eles falam com um processo OpenSearch real. Um fake em memória não é usado como validação de cluster.
