# Agente MCP

Módulo canônico de IA para um agente educacional e um servidor local de Model Context Protocol. Capítulos: 61 primeiro, depois 33 e 35. O laboratório L14 é um gate educacional em processo para valor, expiração, tenant e replay. Ele não prova este serviço.

English: [README.md](README.md)

Este é um módulo de estudo local. Tickets, tenants e usuários são sintéticos. O planejador padrão é `fake-deterministic`. Nenhum LLM real é necessário. O servidor MCP usa o SDK Java oficial `io.modelcontextprotocol.sdk:mcp` 2.2.1 e o transporte stdio do protocolo 2025-11-25. As rotas HTTP em `/api/v1` são a API do agente. Elas não são endpoints MCP.

## O que faz

- `GET /api/v1/tickets` lista tickets sintéticos autorizados para o principal e o tenant autenticados.
- `POST /api/v1/agent/runs` valida o prompt, a allowlist e o orçamento de ferramentas e executa uma ferramenta planejada pelo fake. Uma mudança de status devolve os argumentos propostos e não altera o ticket.
- `POST /api/v1/approvals` grava uma aprovação independente ligada ao nome exato da ferramenta apply, ao hash dos argumentos normalizados, ao principal autenticado, à expiração e ao action id de uso único. Somente admin ou owner.
- `POST /api/v1/actions/{id}/apply` aplica a mudança somente quando essa aprovação coincide. Replay, expiração, adulteração de argumentos e versão obsoleta falham fechado.
- `GET /api/v1/audit` devolve eventos recentes de auditoria do tenant autenticado.
- Rota de operador: `GET /api/v1/ops/diagnostics`.

Usuários: `admin-north`, `owner-north`, `reader-north`, `admin-south`, `reader-south`, `operator`. O tenant vem do cliente autenticado. Um cabeçalho `X-Tenant-Id` do cliente é ignorado.

Ferramentas permitidas: `list_synthetic_tickets`, `propose_ticket_status_change`, `apply_ticket_status_change`. Não há shell, busca de URL, travessia de arquivos, e-mail ou ferramenta de escrita externa.

## Fronteiras de confiança

- HTTP Basic autentica a API do agente. O MCP stdio não tem sessão HTTP. O processo stdio vincula `MCP_PRINCIPAL`, `MCP_TENANT` e `MCP_ROLE` a partir do ambiente. Esse vínculo é uma fronteira de estudo local, não autenticação de produção.
- A saída das ferramentas e os prompts são dados não confiáveis. Texto com cara de instrução não é executado.
- Segredos não são gravados em tickets, aprovações ou auditoria. As senhas ficam em variáveis de ambiente.
- O agente HTTP e o servidor MCP stdio compartilham as mesmas ferramentas de ticket e a mesma política de aprovação. A interoperabilidade de protocolo só é comprovada pelo teste de integração do cliente/servidor stdio.

Veja [docs/adr-0001-stdio-mcp-approval-gate.md](docs/adr-0001-stdio-mcp-approval-gate.md).

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd artificial-intelligence/mcp
export POSTGRES_HOST_PORT=5449
docker compose up -d
export POSTGRES_PORT=5449
export POSTGRES_USER=mcp
export POSTGRES_DB=mcp
export POSTGRES_PASSWORD=mcp-local-only
export MCP_ADMIN_NORTH_PASSWORD=replace-local-admin-north
export MCP_OWNER_NORTH_PASSWORD=replace-local-owner-north
export MCP_READER_NORTH_PASSWORD=replace-local-reader-north
export MCP_ADMIN_SOUTH_PASSWORD=replace-local-admin-south
export MCP_READER_SOUTH_PASSWORD=replace-local-reader-south
export MCP_OPERATOR_PASSWORD=replace-local-operator
../../mvnw -f pom.xml -B spring-boot:run
```

O processo HTTP escuta em `127.0.0.1:8098`. Ele recusa iniciar se uma senha sintética estiver em branco. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usa 5449.

Imagem do Compose: `postgres:18.7`.

Health: `GET /actuator/health`. Readiness verifica o banco.

OpenAPI: `GET /v3/api-docs`.

Servidor MCP stdio, depois de parar o processo HTTP para os dois modos não compartilharem o mesmo terminal:

```bash
export MCP_MODE=stdio
export MCP_PRINCIPAL=admin-north
export MCP_TENANT=tenant-north
export MCP_ROLE=ADMIN
../../mvnw -f pom.xml -B -DskipTests package
java -jar target/mcp.jar
```

Os logs vão para stderr. Stdout fica reservado às mensagens JSON-RPC do MCP.

## Exemplos sintéticos

```bash
curl -sS -u reader-north:replace-local-reader-north \
  http://127.0.0.1:8098/api/v1/tickets

curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"prompt":"propose status for north-1"}' \
  http://127.0.0.1:8098/api/v1/agent/runs
```

Copie `actionId` da resposta de propose, depois aprove e aplique os argumentos exatos propostos:

```bash
curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"actionId":"ACTION_ID"}' \
  http://127.0.0.1:8098/api/v1/approvals

curl -sS -u admin-north:replace-local-admin-north \
  -H 'Content-Type: application/json' \
  -d '{"ticketId":"north-1","status":"IN_PROGRESS","expectedVersion":1}' \
  http://127.0.0.1:8098/api/v1/actions/ACTION_ID/apply
```

Um leitor south não deve ver tickets north. Apply sem aprovação deve devolver 403. Um segundo apply da mesma ação deve devolver 409.

## Exercício de falha

Pare o PostgreSQL. Runs do agente e apply devem falhar de forma clara. Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f artificial-intelligence/mcp/pom.xml -B verify
./mvnw -f artificial-intelligence/mcp/pom.xml -B verify -Pintegration
```

`McpIT` é o modelo HTTP e de política contra PostgreSQL real. `McpProtocolIT` inicia o jar empacotado como servidor MCP stdio e usa o cliente oficial do SDK para initialize, `tools/list` e `tools/call`. Essas duas suítes são separadas. Testes de política não são afirmação de conformidade de protocolo.

## Premissas, SLO e limites

Estes números são premissas hipotéticas de estudo, não medições:

- 10 runs do agente por segundo no pico em um processo local
- p99 do agent-run abaixo de 300 ms para os três tickets sintéticos
- um PostgreSQL e um processo de aplicação

Limites:

- Somente planejador fake determinístico. Não é um LLM.
- A identidade stdio é ambiente de processo, não uma sessão de usuário final.
- Spring AI não é usado. MCP Streamable HTTP não está implementado.
- A suíte oficial de conformidade MCP ficou NOT RUN. Este módulo não afirma conformidade do SDK ou do servidor além dos testes locais de handshake e ferramentas stdio.
- Checagem Java 25 do módulo NOT RUN. CI externo NOT RUN. Build da imagem Docker NOT RUN.

## Diagramas

```mermaid
flowchart LR
  Human -->|HTTP basic| API[Agent API]
  API --> Planner[Fake deterministic planner]
  Planner --> Policy[Allowlist budget approval]
  Policy --> Tools[Synthetic ticket tools]
  Tools --> PG[(PostgreSQL)]
  Client[Official MCP client] -->|stdio JSON-RPC| Server[MCP stdio server]
  Server --> Tools
```

```mermaid
sequenceDiagram
  participant Human
  participant API
  participant Tools
  participant PG as PostgreSQL
  Human->>API: POST /api/v1/agent/runs propose
  API->>Tools: propose_ticket_status_change
  Tools->>PG: store action, no ticket mutation
  API-->>Human: proposed arguments and actionId
  Human->>API: POST /api/v1/approvals
  API->>PG: store single-use approval
  Human->>API: POST /api/v1/actions/{id}/apply
  API->>Tools: apply with exact args
  Tools->>PG: consume approval and update version
  API-->>Human: applied ticket or fail closed
```
