# Recrutamento multi-inquilino

Estudo de caso canônico de um fluxo fictício de recrutamento multi-inquilino. Capítulos: 49 primeiro, depois 20, 33, 56 e 57. Os labs L04, L09, L10 e L11 são modelos educacionais. Eles não comprovam os esquemas PostgreSQL, o isolamento de inquilino, o relay Kafka nem as leituras keyset deste serviço.

English: [README.md](README.md)

Este é um monólito modular. Inquilinos, vagas e candidatos são sintéticos. Não há ranqueamento ou seleção automática, nem PII real, nem esquema de empregador.

## O que faz

- `POST /api/v1/jobs` cria uma vaga. `Idempotency-Key` é obrigatório.
- `POST /api/v1/jobs/{id}/applications` adiciona uma candidatura sintética. `Idempotency-Key` é obrigatório.
- `GET /api/v1/applications?cursor=&status=&limit=` lista o inquilino do chamador com paginação keyset e contagem restrita ao inquilino.
- `PATCH /api/v1/applications/{id}/status` altera o status do pipeline. `If-Match` deve trazer a versão atual.
- `GET /api/v1/applications/{id}/history` devolve o histórico restrito ao inquilino.
- Rotas de admin do inquilino: `GET /api/v1/ops/audit`, `POST /api/v1/ops/retention`, `GET /api/v1/ops/diagnostics`.

Estados: `APPLIED`, `REVIEW`, `INTERVIEW`, `OFFER`, `HIRED`, `REJECTED`. Transições permitidas: `APPLIED→REVIEW|REJECTED`, `REVIEW→INTERVIEW|REJECTED`, `INTERVIEW→OFFER|REJECTED`, `OFFER→HIRED|REJECTED`. `HIRED` e `REJECTED` são terminais.

A associação ao inquilino vem do principal autenticado e da tabela `memberships`. Um cabeçalho `X-Tenant-Id` do cliente é ignorado. Uma candidatura de outro inquilino devolve `404`.

O esquema é compartilhado. Cada vaga, candidato, candidatura e linha de histórico carrega `tenant_id` em chaves, chaves estrangeiras e índices. A cota é 20 candidaturas por inquilino. Uma versão `If-Match` antiga devolve `412`.

Mudanças de status gravam uma linha de outbox na mesma transação. A entrega é at-least-once no tópico `recruitment.events`. A inbox deduplica por ID de evento.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/multi-tenant-recruitment
export POSTGRES_HOST_PORT=5443
export KAFKA_HOST_PORT=9092
docker compose up -d
export POSTGRES_PORT=5443
export POSTGRES_PASSWORD=recruitment-local-only
export RECRUIT_RECRUITER_NORTH_PASSWORD=replace-local-recruiter-north
export RECRUIT_MANAGER_NORTH_PASSWORD=replace-local-manager-north
export RECRUIT_ADMIN_NORTH_PASSWORD=replace-local-admin-north
export RECRUIT_RECRUITER_SOUTH_PASSWORD=replace-local-recruiter-south
export RECRUIT_MANAGER_SOUTH_PASSWORD=replace-local-manager-south
export RECRUIT_ADMIN_SOUTH_PASSWORD=replace-local-admin-south
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8093`. Recusa iniciar se uma senha sintética estiver em branco. A porta 5432 já estava em uso na máquina de verificação, então o smoke usou 5443.

Saúde: `GET /actuator/health`. OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u recruiter-north:replace-local-recruiter-north \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-job-1' \
  -d '{"title":"synthetic-backend"}' \
  http://127.0.0.1:8093/api/v1/jobs
```

## Ensaio de falha

Pause o Kafka depois que o Compose estiver saudável. A criação ainda confirma a vaga e a linha de outbox. Depois do unpause, o relay alcança. Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B verify
./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7 e Kafka 4.4.0 reais. Não simulam o banco nem o broker.

## Premissas, SLO e limites

Estes números são premissas hipotéticas de estudo, não medições:

- 10 escritas de candidatura por segundo no pico
- p99 de escrita abaixo de 200 ms em um processo local
- um PostgreSQL, um broker Kafka, um processo de aplicação

Limites: códigos sintéticos apenas; sem ranqueamento; RLS documentado e não habilitado. Checagem Java 25 NOT RUN. CI externo NOT RUN. Build da imagem Docker NOT RUN.

## Diagramas

```mermaid
flowchart LR
  Recrutador -->|HTTP basic| API[API de recrutamento]
  API --> PG[(PostgreSQL esquema compartilhado)]
  API --> Outbox[Outbox]
  Outbox --> Kafka[Kafka recruitment.events]
```
