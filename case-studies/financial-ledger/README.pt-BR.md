# Livro-razão financeiro

Estudo de caso canônico de um livro-razão educacional imutável de partidas dobradas. Capítulos: 48 primeiro, depois 14, 15 e 19. Os labs L07 e L11 são modelos educacionais. Eles não provam os schemas PostgreSQL, o bloqueio nem as leituras keyset deste serviço.

English: [README.md](README.md)

Este módulo é um monólito modular. Os valores são unidades menores inteiras sintéticas. Não há dinheiro real, apresentação GAAP nem alegação de conformidade.

## O que faz

- `POST /api/v1/journals` lança um diário equilibrado. `Idempotency-Key` é obrigatório.
- `POST /api/v1/journals/{id}/reverse` lança um único diário compensatório. `Idempotency-Key` é obrigatório.
- `GET /api/v1/accounts/{id}/balance` devolve o saldo projetado de uma conta que o chamador pode ler.
- `GET /api/v1/accounts/{id}/entries?cursor=&limit=` devolve páginas keyset das entradas lançadas.
- `GET /api/v1/ops/reconciliation` compara cada projeção com `SUM(journal_entries.amount_minor)`.
- `GET /api/v1/ops/diagnostics` devolve a contagem de diários, de entradas e de divergências.

Convenção de sinal: um valor positivo aumenta o saldo armazenado da conta. Um valor negativo o diminui. Uma transferência de 100 de `cash-a` para `cash-b` é `cash-a -100` e `cash-b +100`. As entradas com sinal de um diário devem somar zero.

Um diário tem de 2 a 8 entradas. Uma conta aparece no máximo uma vez. Cada valor é um inteiro diferente de zero entre -1.000.000 e 1.000.000. As moedas são `USD` e `EUR`. Toda conta do diário deve usar a moeda do diário. O ator do lançamento deve ser dono de todas as contas. Conta alheia devolve `404`.

Contas `CASH` não podem ficar negativas. Contas `EQUITY` podem ficar negativas para uma fonte sintética financiar o caixa. Diários, entradas e linhas de auditoria lançados são imutáveis. A correção é um diário de reversão cujo source id é `reversal:{journalId}`. Um diário pode ser revertido uma vez. Uma reversão não pode ser revertida.

Os source ids são únicos. A idempotência usa principal, ação (`POST` ou `REVERSE`) e chave, mais um hash do payload. A mesma chave com payload diferente devolve `409`.

Contas semeadas, todas começando em zero:

| Conta | Dono | Moeda | Tipo |
| --- | --- | --- | --- |
| `cash-a` | `owner-a` | USD | CASH |
| `cash-b` | `owner-a` | USD | CASH |
| `equity-a` | `owner-a` | USD | EQUITY |
| `cash-c` | `owner-b` | USD | CASH |
| `eur-a` | `owner-a` | EUR | CASH |

Donos leem as próprias contas. O auditor lê qualquer conta e as rotas de ops. Donos não abrem rotas de ops.

O serviço bloqueia as linhas de `account_balances` em ordem crescente de id da conta, insere o diário e as entradas e atualiza a projeção de saldo na mesma transação. Um trigger de restrição diferido no PostgreSQL rejeita um diário com menos de duas entradas ou cuja soma com sinal não seja zero. Triggers rejeitam update ou delete de diários, entradas e do log de auditoria.

Não há tópico Kafka nem outbox. O registro durável é o diário, as entradas e o log de auditoria. Este módulo não afirma entrega de eventos.

Normas contábeis, imposto, custódia e licenciamento regulatório são não-objetivos. Este módulo não é um produto financeiro e não é aconselhamento de conformidade.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/financial-ledger
export POSTGRES_HOST_PORT=5442
docker compose up -d
export POSTGRES_PORT=5442
export POSTGRES_PASSWORD=ledger-local-only
export LEDGER_OWNER_A_PASSWORD=replace-local-owner-a
export LEDGER_OWNER_B_PASSWORD=replace-local-owner-b
export LEDGER_AUDITOR_PASSWORD=replace-local-auditor
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8092`. Ele recusa iniciar se uma senha sintética estiver em branco. A porta 5432 do host já estava em uso na máquina de verificação, então o smoke usou 5442.

Health: `GET /actuator/health`. A readiness verifica o banco.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

Financie `cash-a` a partir do equity e depois transfira para `cash-b`:

```bash
curl -sS -u owner-a:replace-local-owner-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-fund-1' \
  -d '{"sourceId":"source-fund-1","currency":"USD","entries":[{"accountId":"equity-a","amountMinor":-1000},{"accountId":"cash-a","amountMinor":1000}]}' \
  http://127.0.0.1:8092/api/v1/journals

curl -sS -u owner-a:replace-local-owner-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-xfer-1' \
  -d '{"sourceId":"source-xfer-1","currency":"USD","entries":[{"accountId":"cash-a","amountMinor":-250},{"accountId":"cash-b","amountMinor":250}]}' \
  http://127.0.0.1:8092/api/v1/journals
```

Repita a mesma chave para reproduzir a resposta armazenada. Depois leia o saldo e reverta:

```bash
curl -sS -u owner-a:replace-local-owner-a \
  http://127.0.0.1:8092/api/v1/accounts/cash-a/balance

curl -sS -u owner-a:replace-local-owner-a \
  -H 'Idempotency-Key: smoke-rev-1' \
  -X POST http://127.0.0.1:8092/api/v1/journals/{id}/reverse
```

Reconciliação do auditor:

```bash
curl -sS -u auditor:replace-local-auditor \
  http://127.0.0.1:8092/api/v1/ops/reconciliation
```

## Drill de falha

Pause o PostgreSQL depois que o Compose estiver saudável. Um lançamento deve falhar e a readiness deve sair de `UP`. Depois do unpause, um novo lançamento funciona. Veja [docs/failure-drill.md](docs/failure-drill.md).

Backup e restore no banco Compose descartável: [docs/backup-restore-drill.md](docs/backup-restore-drill.md).

## Testes

```bash
./mvnw -f case-studies/financial-ledger/pom.xml -B verify
./mvnw -f case-studies/financial-ledger/pom.xml -B verify -Pintegration
```

Os testes de integração sobem um container real do PostgreSQL 18.7. Eles não simulam o banco.

## Premissas, SLO e limites

Estes números são premissas hipotéticas de estudo, não medições:

- 20 lançamentos de diário por segundo no pico
- p99 de lançamento abaixo de 200 ms em um processo local
- um PostgreSQL e um processo de aplicação

Limites:

- Somente USD e EUR sintéticos. Sem conversão.
- Somente unidades menores inteiras. Sem float.
- Convenção de sinal educacional, não uma apresentação de plano de contas.
- Um insert SQL bruto de um diário sem entradas fica fora do caminho da aplicação. O trigger diferido corre quando uma entrada é inserida.
- Checagem Java 25 do módulo NOT RUN. CI externo NOT RUN. Build da imagem Docker NOT RUN.

## Diagramas

```mermaid
flowchart LR
  Owner -->|HTTP basic| API[Ledger API]
  Auditor -->|HTTP basic| API
  API --> PG[(PostgreSQL journals, entries, balances, audit)]
```

```mermaid
sequenceDiagram
  participant Owner
  participant API
  participant PG as PostgreSQL
  Owner->>API: POST /api/v1/journals
  API->>PG: lock balances in account-id order
  API->>PG: insert journal, entries, projection, audit
  PG-->>API: deferred sum-zero check
  API-->>Owner: 201 journal
```

```mermaid
sequenceDiagram
  participant Owner
  participant API
  participant PG as PostgreSQL
  Owner->>API: POST /api/v1/journals/{id}/reverse
  API->>PG: unique reversal plus negated entries
  API-->>Owner: 201 compensating journal
  Owner->>API: reverse again with a new key
  API-->>Owner: 409 already reversed
```
