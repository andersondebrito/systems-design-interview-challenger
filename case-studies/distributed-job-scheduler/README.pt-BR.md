# Agendador distribuído de jobs

Estudo de caso canônico de um agendador persistente. Capítulos: 40 primeiro, depois 11, 12 e 27. Os laboratórios L05 e L08 são modelos educacionais. Eles não provam as reivindicações PostgreSQL, os leases nem o fencing do sink deste serviço.

English: [README.md](README.md)

Este módulo executa somente jobs de demonstração em lista permitida. Ele não executa comandos de shell, código arbitrário nem chamadas de rede de saída. Expressões cron estão documentadas como extensão posterior e não estão implementadas.

## O que faz

- `POST /api/v1/jobs` cria um job único ou um job de intervalo fixo limitado. `Idempotency-Key` é obrigatório. A resposta é `201` e `ACTIVE`.
- `GET /api/v1/jobs/{id}` devolve um job do chamador.
- `POST /api/v1/jobs/{id}/pause` e `/resume` alteram o estado do agendamento.
- `GET /api/v1/jobs/{id}/runs` lista as execuções das ocorrências.
- `GET /api/v1/ops/backlog` do operador mostra contagens de jobs e execuções.

Os estados do job são `ACTIVE`, `PAUSED` e `COMPLETED`. Os estados da execução são `PENDING`, `RUNNING`, `SUCCEEDED`, `FAILED` e `RETRY_SCHEDULED`.

Os workers reivindicam linhas com `FOR UPDATE SKIP LOCKED`, tomam um lease e incrementam a geração de fencing. O sink de efeito confere essa geração, o ID do worker e a expiração do lease na mesma transação da escrita do efeito. Um worker atrasado é rejeitado. Os handlers são idempotentes: o sink grava um efeito por ID de execução. O módulo não afirma efeitos exatamente uma vez.

A política de misfire padrão é `COALESCE`: só a última ocorrência perdida é criada. `CATCH_UP` cria até `catchUpLimit` ocorrências perdidas por poll e continua nos polls seguintes. A recorrência fica limitada a 1–24 ocorrências e a um intervalo de 60–86400 segundos.

Os horários são `Instant` em UTC. O `Clock` injetado é a autoridade para vencimento e expiração de lease. Desvio de relógio entre workers pode tomar um lease cedo; o fencing ainda protege o sink. Se o PostgreSQL cair, as reivindicações param. O processo não recorre a exclusividade em processo.

## Inicialização

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/distributed-job-scheduler
export POSTGRES_HOST_PORT=5435
docker compose up -d
export POSTGRES_PORT=5435
export POSTGRES_USER=scheduler
export POSTGRES_DB=job_scheduler
export POSTGRES_PASSWORD=scheduler-local-only
export SCHEDULER_CLIENT_A_PASSWORD=replace-local-client-a
export SCHEDULER_CLIENT_B_PASSWORD=replace-local-client-b
export SCHEDULER_OPERATOR_PASSWORD=replace-local-operator
export WORKER_ID=worker-1
export APP_PORT=8084
../../mvnw -f pom.xml -B spring-boot:run
```

Um segundo worker local compartilha o mesmo banco:

```bash
export WORKER_ID=worker-2
export APP_PORT=8085
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em loopback. Ele recusa iniciar se uma senha sintética estiver em branco. O Compose publica o PostgreSQL somente em loopback.

Saúde: `GET /actuator/health`. A prontidão verifica o banco.

OpenAPI: `GET /v3/api-docs`.

CLI de backlog:

```bash
SCHEDULER_OPERATOR_PASSWORD=replace-local-operator APP_PORT=8084 bash scripts/backlog.sh
```

## Exemplos sintéticos

```bash
curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-job-a1' \
  -d '{"jobType":"SYNTHETIC_REPORT","scheduleKind":"ONE_TIME","runAt":"2026-12-28T12:00:00Z","payload":{"reportName":"daily"}}' \
  http://127.0.0.1:8084/api/v1/jobs
```

Use um `runAt` já vencido e consulte `GET /api/v1/jobs/{id}/runs` até a execução ficar `SUCCEEDED`.

## Contexto

```mermaid
flowchart LR
  Client --> API[API do agendador em loopback]
  API --> PG[(PostgreSQL)]
  Worker1[Worker 1] --> PG
  Worker2[Worker 2] --> PG
  Worker1 --> Sink[Sink de efeito]
  Worker2 --> Sink
  Sink --> PG
```

## Reivindicar, cercar e gravar

```mermaid
sequenceDiagram
  participant W as Worker
  participant P as PostgreSQL
  participant S as Sink de efeito
  W->>P: Reivindicação SKIP LOCKED e incremento da geração
  W->>S: Escrita do efeito com geração e lease
  S->>P: Rejeita se geração, dono ou lease estiver atrasado
  S->>P: Insere um efeito por ID de execução
  W->>P: Marca SUCCEEDED somente com a mesma geração
```

## Eventos

Os eventos ficam em `job_events`. Este módulo não usa tópico Kafka.

| Campo | Significado |
| --- | --- |
| `eventId` | ID único do evento |
| `eventType` | `job.created`, `job.paused`, `job.resumed`, `run.claimed`, `run.succeeded`, `run.failed`, `run.retry_scheduled`, `effect.stale_rejected` |
| `eventVersion` | `1` |
| `occurredAt` | Instante UTC |
| `correlationId` | Correlação do pedido ou do job |
| `jobId` / `runId` | Identidade do agregado |
| `status` | Estado depois do evento |

A ordem é por job, conforme as linhas são inseridas. A entrega a um broker externo está fora de escopo.

## Premissas, SLO e custo

Estes números são premissas hipotéticas de estudo, não medições.

- Capacidade: 20 criações/s e 50 reivindicações/s em um PostgreSQL local.
- SLO: 99% dos relatórios sintéticos vencidos chegam a `SUCCEEDED` em 15 segundos com o banco saudável.
- Custo: um par de processos locais e um contêiner PostgreSQL. Nenhuma API paga.

## Trade-offs

Veja [docs/adr-0001-claim-lease-fencing.md](docs/adr-0001-claim-lease-fencing.md).

## Drill de falha

Veja [docs/failure-drill.md](docs/failure-drill.md).

## Testes

```bash
./mvnw -f case-studies/distributed-job-scheduler/pom.xml -B verify
./mvnw -f case-studies/distributed-job-scheduler/pom.xml -B verify -Pintegration
```

Os testes de unidade cobrem lista permitida, agendamento vencido, misfire, pausa/retomada, retries e lease antigo com relógio injetado. Os testes de integração usam PostgreSQL com Testcontainers para reivindicações concorrentes, recuperação de lease, rejeição de sink atrasado, deduplicação de ocorrência, reinício, interrupção entre efeito e conclusão, e leitura cruzada entre donos.

## Limites

- Um tipo de job em lista permitida: `SYNTHETIC_REPORT`.
- Sem analisador cron.
- Sem sincronização de relógio multi-região.
- A evidência local de unidade e integração não é garantia de produção.
