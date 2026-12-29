# RAG

Módulo canônico de IA para uma base de conhecimento sintética com respostas fundamentadas. Capítulos: 60 primeiro, depois 59 e 33. O laboratório L13 é um modelo educacional em processo de cosseno exato com filtros de tenant, ACL e exclusão. Ele não prova este serviço.

English: [README.md](README.md)

Este é um módulo de estudo local. Documentos, tenants e usuários são sintéticos. O embedder padrão é uma fixture local determinística de dimensão 8. O provedor de resposta padrão é um stub extrativo. Nenhum dos dois é um modelo semântico ou um LLM. O provedor real opcional permanece desligado e exige consentimento explícito do operador. Nenhuma API paga ou externa é chamada.

A abordagem de recuperação segue o módulo de bancos vetoriais por desenho: embeddings de fixture local, cosseno pgvector e filtros de ACL antes do ranking. Este módulo compila de forma independente e não depende de `artificial-intelligence/vector-databases`.

## O que faz

- `POST /api/v1/knowledge/documents` grava um documento, chunks estáveis, source id, versão, ACL e modelo/versão de embedding. Somente admin ou owner.
- `PATCH /api/v1/knowledge/documents/{id}/acl` substitui a ACL para que um ask posterior veja a nova permissão.
- `DELETE /api/v1/knowledge/documents/{id}` faz exclusão lógica. Asks posteriores não recuperam o documento.
- `POST /api/v1/ask` aceita uma consulta limitada (máximo 500 caracteres) e `topK` (1–8). A resposta contém `answer`, `citations` com IDs de chunk/documento/fonte e localizações, e `abstained`.
- Rota de operador: `GET /api/v1/ops/diagnostics`.

Usuários: `admin-north`, `owner-north`, `reader-north`, `admin-south`, `reader-south`, `operator`. O tenant vem do cliente autenticado. Um cabeçalho `X-Tenant-Id` do cliente é ignorado.

## Fundamentação, chunking e prompt

Os chunks usam um limite documentado de 240 caracteres e no máximo 8 chunks. A hipótese de estudo é 4 caracteres por token, então um chunk tem cerca de 60 tokens. Os IDs de chunk são UUIDs estáveis derivados de tenant, fonte, versão e ordinal. As localizações têm o formato `doc-east#0`.

A recuperação ordena a distância de cosseno do pgvector depois de filtros SQL de tenant, linhas vivas, ACL e modelo/versão/dimensão compatíveis. O serviço não toma um topK global e depois descarta linhas não autorizadas.

A montagem do prompt mantém `system`, `user` e `data` separados. O texto recuperado não é confiável. O stub extrativo não executa instruções encontradas na consulta ou em um documento. Uma resposta fundamentada deve citar IDs de chunks recuperados. Evidência ausente, fatos conflitantes, timeout ou estouro de orçamento de contexto devolve `abstained: true` sem citações.

Veja [docs/adr-0001-grounded-extractive-rag.md](docs/adr-0001-grounded-extractive-rag.md).

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd artificial-intelligence/rag
export POSTGRES_HOST_PORT=5448
docker compose up -d
export POSTGRES_PORT=5448
export POSTGRES_PASSWORD=rag-local-only
export RAG_ADMIN_NORTH_PASSWORD=replace-local-admin-north
export RAG_OWNER_NORTH_PASSWORD=replace-local-owner-north
export RAG_READER_NORTH_PASSWORD=replace-local-reader-north
export RAG_ADMIN_SOUTH_PASSWORD=replace-local-admin-south
export RAG_READER_SOUTH_PASSWORD=replace-local-reader-south
export RAG_OPERATOR_PASSWORD=replace-local-operator
export RAG_REAL_PROVIDER_ENABLED=false
export RAG_REAL_PROVIDER_CONSENT=false
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8097`. Ele recusa iniciar se uma senha sintética estiver em branco ou se a extensão `vector` estiver ausente. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usa 5448.

Imagem do Compose: `pgvector/pgvector:1.0.0-pg18`.

Saúde: `GET /actuator/health`. A prontidão verifica o banco.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"sourceId":"doc-east","title":"East fixture","body":"east code is EAST-17","acl":["admin-north","reader-north"]}' \
  http://127.0.0.1:8097/api/v1/knowledge/documents

curl -sS -u reader-north:replace-local-reader-north \
  -H 'Content-Type: application/json' \
  -d '{"query":"What is the east code?","topK":3}' \
  http://127.0.0.1:8097/api/v1/ask
```

Um leitor do sul não deve ver documentos do norte:

```bash
curl -sS -u reader-south:replace-local-reader-south \
  -H 'Content-Type: application/json' \
  -d '{"query":"What is the east code?","topK":3}' \
  http://127.0.0.1:8097/api/v1/ask
```

## Avaliação

`RagEvalIT` executa 17 casos sintéticos: respondível, não respondível, evidência conflitante, distrator, não autorizado, injeção, excluído, revogado e cruzamento de tenant. As métricas usam denominadores exatos:

- recall@K de recuperação: média sobre casos respondíveis cuja fonte esperada deve aparecer no topK autorizado
- validade de citação: respostas citadas cujos IDs de citação são subconjunto dos chunks recuperados, divididas pelas respostas citadas
- acurácia de abstenção: casos cujo flag `abstained` coincide com a fixture, divididos por 17

A fixture local e o stub extrativo são determinísticos e não semânticos. Esses números não são notas de qualidade de LLM. Nenhuma execução de LLM-as-judge foi feita. O teste do provedor real opcional está **NOT RUN**.

## Drill de falha

Pare o PostgreSQL, ou inicie o processo contra um PostgreSQL sem pgvector. O ask deve falhar de forma clara. Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f artificial-intelligence/rag/pom.xml -B verify
./mvnw -f artificial-intelligence/rag/pom.xml -B verify -Pintegration
```

Os testes de integração sobem um container real `pgvector/pgvector:1.0.0-pg18`. Eles não simulam PostgreSQL nem pgvector. Os testes do provedor falso ficam separados de qualquer teste de LLM real.

## Hipóteses, SLO e limites

Estes números são hipóteses de estudo, não medições:

- 10 asks por segundo no pico em um processo local
- p99 de ask abaixo de 300 ms para algumas centenas de chunks sintéticos
- um PostgreSQL com pgvector e um processo de aplicação

Limites:

- Somente embeddings de fixture local e stub extrativo. Não é um modelo semântico nem um LLM.
- A dimensão está fixa em 8 neste incremento.
- Spring AI não é usado. Um BOM compatível não foi necessário para os fakes padrão.
- O provedor real permanece desligado. Não há transmissão externa sem consentimento do operador.
- Checagem Java 25 do módulo NOT RUN. CI externo NOT RUN. Build da imagem Dockerfile NOT RUN. Teste do provedor real NOT RUN.

## Diagramas

```mermaid
flowchart LR
  Admin -->|HTTP basic| API[RAG API]
  Reader -->|HTTP basic| API
  API --> Fixture[Local fixture embedder]
  API --> PG[(PostgreSQL pgvector)]
  PG --> Filter[ACL and deletion filter]
  Filter --> Rank[Exact cosine topK]
  Rank --> Prompt[System / user / data]
  Prompt --> Stub[Extractive stub]
  Stub --> Answer[Answer + citations + abstained]
```

```mermaid
sequenceDiagram
  participant Reader
  participant API
  participant PG as PostgreSQL pgvector
  participant Stub as Extractive stub
  Reader->>API: POST /api/v1/ask
  API->>API: Authenticate and resolve tenant
  API->>PG: Filter tenant, ACL, deletion, model
  PG->>PG: Rank remaining chunks by cosine
  PG-->>API: authorized topK chunks
  API->>Stub: system, user, untrusted data
  Stub-->>API: answer, citation IDs, or abstain
  API-->>Reader: 200 grounded or abstained response
```
