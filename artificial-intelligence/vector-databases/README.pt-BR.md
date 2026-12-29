# Bancos vetoriais

Módulo canônico de IA para um repositório sintético de documentos com PostgreSQL pgvector e recuperação híbrida. Capítulos: 59 primeiro, depois 18 e 33. O laboratório L13 é um modelo educacional em processo de cosseno exato com filtros de tenant, ACL e exclusão. Ele não prova este serviço.

English: [README.md](README.md)

Este é um módulo local de estudo. Documentos, tenants e usuários são sintéticos. O embedder padrão é um fixture local determinístico com dimensão 8 e geometria conhecida. Ele não é um modelo de qualidade semântica. Nenhuma API paga ou externa de embedding está configurada.

## O que faz

- `POST /api/v1/documents` grava documento, chunks, source id, versão, ACL, dimensão do vetor e modelo/versão do embedding. Somente admin ou owner.
- `PATCH /api/v1/documents/{id}/acl` substitui a ACL para que a consulta seguinte veja a nova permissão.
- `DELETE /api/v1/documents/{id}` faz exclusão lógica. Consultas posteriores não devolvem o documento.
- `POST /api/v1/retrieval/query` aceita `topK` limitado (1–20), texto opcional, vetor explícito opcional e modo `exact`, `ann` ou `hybrid`.
- Rotas de operador: `GET /api/v1/ops/diagnostics`, `POST /api/v1/ops/reembed`, `POST /api/v1/ops/rebuild-index`.

Usuários: `admin-north`, `owner-north`, `reader-north`, `admin-south`, `reader-south`, `operator`. O tenant vem do cliente autenticado. Um cabeçalho `X-Tenant-Id` do cliente é ignorado.

## Regras de recuperação

O modo exato ordena pela distância de cosseno do pgvector depois dos filtros SQL de tenant, linhas vivas, ACL e modelo/versão/dimensão compatíveis. O serviço não busca um topK global para depois descartar linhas não autorizadas.

O modo ANN usa o índice HNSW de cosseno (`m = 16`, `ef_construction = 64`, `ef_search = 40`). O modo híbrido combina ranks vetoriais exatos e ranks lexicais com reciprocal rank fusion `k = 60`. Empates desempatam pelo id do documento.

Vetores precisam ser finitos, não nulos e de dimensão 8. Embeddings de outro modelo ou versão são rejeitados. Veja [docs/adr-0001-pgvector-acl-before-rank.md](docs/adr-0001-pgvector-acl-before-rank.md).

O fixture local mapeia tokens como `east`/`axis0` e `north`/`axis1` em eixos fixos e depois normaliza em L2. Os testes também podem enviar um vetor explícito. Esse fixture serve para geometria e autorização.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd artificial-intelligence/vector-databases
export POSTGRES_HOST_PORT=5446
docker compose up -d
export POSTGRES_PORT=5446
export POSTGRES_PASSWORD=vectors-local-only
export VECTORS_ADMIN_NORTH_PASSWORD=replace-local-admin-north
export VECTORS_OWNER_NORTH_PASSWORD=replace-local-owner-north
export VECTORS_READER_NORTH_PASSWORD=replace-local-reader-north
export VECTORS_ADMIN_SOUTH_PASSWORD=replace-local-admin-south
export VECTORS_READER_SOUTH_PASSWORD=replace-local-reader-south
export VECTORS_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8096`. Ele recusa iniciar se uma senha sintética estiver em branco ou se a extensão `vector` estiver ausente. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usa 5446.

Imagem do Compose: `pgvector/pgvector:1.0.0-pg18`.

Health: `GET /actuator/health`. Readiness verifica o banco.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"sourceId":"doc-east","title":"East fixture","body":"east axis0 synthetic note","acl":["admin-north","reader-north"],"vector":[1,0,0,0,0,0,0,0]}' \
  http://127.0.0.1:8096/api/v1/documents

curl -sS -u reader-north:replace-local-reader-north \
  -H 'Content-Type: application/json' \
  -d '{"vector":[1,0,0,0,0,0,0,0],"topK":3,"mode":"exact"}' \
  http://127.0.0.1:8096/api/v1/retrieval/query

curl -sS -u reader-north:replace-local-reader-north \
  -H 'Content-Type: application/json' \
  -d '{"text":"east axis0","vector":[1,0,0,0,0,0,0,0],"topK":3,"mode":"hybrid"}' \
  http://127.0.0.1:8096/api/v1/retrieval/query
```

Um leitor south não deve ver documentos north:

```bash
curl -sS -u reader-south:replace-local-reader-south \
  -H 'Content-Type: application/json' \
  -d '{"vector":[1,0,0,0,0,0,0,0],"topK":3,"mode":"exact"}' \
  http://127.0.0.1:8096/api/v1/retrieval/query
```

## Drill de falha

Pare o PostgreSQL, ou inicie o processo contra um PostgreSQL sem pgvector. A recuperação deve falhar de forma clara. Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f artificial-intelligence/vector-databases/pom.xml -B verify
./mvnw -f artificial-intelligence/vector-databases/pom.xml -B verify -Pintegration
```

Os testes de integração sobem um container real `pgvector/pgvector:1.0.0-pg18`. Eles não simulam PostgreSQL nem pgvector.

## Atualização de índice, reembedding e armazenamento

O HNSW atualiza quando chunks são inseridos. A exclusão lógica mantém as linhas de chunk; as consultas juntam somente documentos vivos. `POST /api/v1/ops/rebuild-index` reindexa `chunks_embedding_hnsw_idx`. Mudança de modelo, versão ou dimensão exige reembedding com `POST /api/v1/ops/reembed` e, se a dimensão mudar, uma nova migração Flyway. Embeddings mistos nunca são comparados.

Hipótese de armazenamento, não uma medição: 8 valores float4 ocupam 32 bytes mais o overhead do PostgreSQL. Um milhão de chunks ficaria na ordem de dezenas de megabytes de vetores brutos, mais a memória do grafo HNSW. Trate isso como estimativa de estudo.

## Segurança da recuperação

A autorização é aplicada em SQL antes do ranking. O tenant vem do principal autenticado. Documentos excluídos e ACLs revogadas desaparecem na consulta seguinte. Os rótulos de métrica permanecem grosseiros e não incluem texto nem vetores.

## Premissas, SLO e limites

Estes números são hipóteses de estudo, não medições:

- 20 consultas por segundo no pico em um processo local
- p99 de consulta exata abaixo de 200 ms para algumas centenas de chunks sintéticos
- um PostgreSQL com pgvector e um processo de aplicação

Limites:

- Somente embeddings do fixture local. Não é um modelo semântico.
- A dimensão fica fixa em 8 neste incremento.
- O reembed é limitado a 200 documentos vivos.
- O recall ANN depende do conjunto sintético e das configurações do índice. Não há alegação de recall de produção.
- Checagem Java 25 do módulo NOT RUN. CI externo NOT RUN. Build da imagem Docker NOT RUN.

## Diagramas

```mermaid
flowchart LR
  Admin -->|HTTP basic| API[API vetorial]
  Reader -->|HTTP basic| API
  API --> Fixture[Embedder fixture local]
  API --> PG[(PostgreSQL pgvector)]
  PG --> Exact[Cosseno exato após filtro ACL]
  PG --> ANN[HNSW opcional]
  PG --> Lex[tsvector lexical]
  Exact --> Hybrid[Híbrido RRF]
  Lex --> Hybrid
```

```mermaid
sequenceDiagram
  participant Reader
  participant API
  participant PG as PostgreSQL pgvector
  Reader->>API: POST /api/v1/retrieval/query
  API->>API: Autentica e resolve o tenant
  API->>PG: Filtra tenant, ACL, exclusão e modelo
  PG->>PG: Ordena os chunks restantes por cosseno
  PG-->>API: topK hits vivos e autorizados
  API-->>Reader: 200 hits
```
