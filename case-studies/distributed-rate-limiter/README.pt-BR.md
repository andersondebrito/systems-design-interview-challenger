# Limitador de taxa distribuído

Estudo de caso canônico de um token bucket no lado da aplicação, compartilhado pelo Redis. Capítulos: 38 primeiro, depois 12, 13 e 27. Os laboratórios L03, L04 e L08 são modelos educacionais. Eles não provam o caminho Lua no Redis, o failover nem a aplicação do filtro deste serviço.

English: [README.md](README.md)

## O que faz

- `POST /api/v1/admissions` pede uma decisão a uma política nomeada. O custo é validado de 1 até o máximo da política. Uma permissão devolve `200` com os tokens restantes. Uma recusa devolve `429` com `Retry-After`.
- `GET /api/v1/sample` é um endpoint protegido. Um filtro gasta um token da política `sample` antes do handler.
- `GET /api/v1/low-risk` usa a política explícita de fail-open. Se o Redis estiver indisponível, a requisição segue e a resposta traz `X-RateLimit-Fallback: fail-open`.
- A identidade vem do HTTP Basic. O limitador ignora cabeçalhos de identidade enviados pelo cliente.
- Uma chave hash no Redis guarda o bucket. Um script Lua lê `TIME` do Redis, limita tempo decorrido negativo, recarrega com milli-tokens de ponto fixo, consome o custo e define o TTL em uma operação atômica.

Não há schema SQL. Os campos hash `tokens` e `ts` são o armazenamento. As chaves usam o formato `rl:{principal:policy}` para que a hash tag mantenha uma decisão em um único slot. O script toca uma única chave.

## Subida

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/distributed-rate-limiter
docker compose up -d
export RATE_LIMITER_CLIENT_A_PASSWORD=replace-local-client-a
export RATE_LIMITER_CLIENT_B_PASSWORD=replace-local-client-b
../../mvnw -f pom.xml -B spring-boot:run
```

O processo faz bind em `127.0.0.1:8081`. Ele recusa subir se a senha de um cliente sintético estiver em branco. O Compose publica o Redis somente em loopback. Se a porta 6379 do host já estiver ocupada, defina `REDIS_HOST_PORT` e `REDIS_PORT` para uma porta livre.

Health: `GET /actuator/health`. A readiness inclui o Redis.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -d '{"policy":"demo","cost":1}' \
  http://127.0.0.1:8081/api/v1/admissions

# Repita até esvaziar o bucket demo e então:
curl -sS -D - -u client-a:replace-local-client-a \
  -H 'Content-Type: application/json' \
  -d '{"policy":"demo","cost":1}' \
  http://127.0.0.1:8081/api/v1/admissions

curl -sS -u client-a:replace-local-client-a \
  http://127.0.0.1:8081/api/v1/sample
```

Um smoke local em 2026-12-28 esgotou `client-a` na política `demo` e observou:

- sexta admissão: `429`, `RateLimit-Remaining: 0`, `Retry-After: 1`
- `client-b` na mesma política: `200`, remaining `4`
- `GET /api/v1/sample`: `200`, `RateLimit-Policy: sample`

O teste determinístico de dois clientes é `RateLimiterIT.twoClientDemoLeavesTheSecondClientIndependent`: `client-a` recebeu 5 permissões e 1 recusa; `client-b` ainda recebeu `200`.

## Políticas

Os padrões independem de tenant e ficam em `application.yml`.

| Política | Capacidade | Recarga | Modo de falha | Uso |
| --- | --- | --- | --- | --- |
| `demo` | 5 | 1000 milli-tokens/s | closed | API de admissões |
| `sample` | 3 | 1000 milli-tokens/s | closed | `/api/v1/sample` |
| `low-risk` | 20 | 5000 milli-tokens/s | open | `/api/v1/low-risk` |
| `burst` | 8 | 0 | closed | prova de concorrência |

O TTL fica limitado a 1..3600 segundos. A capacidade fica limitada a 1..10000. Nomes de principal seguem `^[a-z0-9][a-z0-9-]{0,31}$`. Esses limites restringem a cardinalidade das chaves para os clientes sintéticos.

## Contexto

```mermaid
flowchart LR
  Client --> API[Limitador em loopback]
  API --> Redis[(Bucket no Redis)]
```

## Decisão de admissão

```mermaid
sequenceDiagram
  participant C as Cliente
  participant A as API
  participant R as Redis
  C->>A: POST /api/v1/admissions
  A->>A: autentica o principal Basic
  A->>R: EVAL token-bucket.lua em rl:{principal:policy}
  R-->>A: allowed, remaining, retry, limit
  alt permitido
    A-->>C: 200 remaining e cabeçalhos de limite
  else recusado
    A-->>C: 429 Retry-After
  else Redis indisponível e fail closed
    A-->>C: 503
  end
```

## Limites do algoritmo

- Os números Lua do Redis são doubles IEEE. Os valores armazenados ficam na faixa inteira exata usada por este módulo.
- Os tokens restantes são tokens inteiros. Milli-tokens fracionários podem restar após uma recusa.
- `Retry-After` é em segundos inteiros, arredondado para cima, e no mínimo 1 quando a recarga é positiva.
- Tempo decorrido negativo é limitado a 0, então um recuo de relógio não cria tokens.
- Um reinício ou failover do Redis pode perder o estado do bucket em memória e devolver um bucket cheio ao principal.
- Uma chave quente serializa as decisões de um principal e uma política em um nó Redis. Este módulo não fragmenta um único bucket.
- Não há garantia exata global ou geo-distribuída. Um primário Redis é dono da decisão de uma chave.

## Comparação

| Desenho | O que entrega | O que custa |
| --- | --- | --- |
| Token bucket local | Sem salto de rede | Cada processo tem o próprio orçamento |
| Janela fixa | Contador e TTL simples | Rajada na borda da janela |
| Janela deslizante | Admissão mais suave | Mais estado ou logs aproximados |
| Alocação de quota | Fatia previsível por instância | Quota ociosa; coordenação extra |
| Este token bucket no Redis | Rajada e recarga compartilhadas para uma chave | Disponibilidade do Redis e latência de chave quente |

Veja [docs/adr-0001-token-bucket.md](docs/adr-0001-token-bucket.md).

## Premissas

Estes números são premissas hipotéticas de estudo. Eles não são medições.

| Item | Premissa |
| --- | --- |
| Política demo | Rajada de 5 tokens, recarga de 1 token por segundo |
| SLO local | Uma admissão em loopback completa contra um Redis local. Sem alvo público de disponibilidade |
| Timeout do Redis | 200 ms de conexão e de comando |
| Custo | Um Redis local. Nenhuma conta de nuvem é estimada |
| Cardinalidade | Dois principais sintéticos e quatro políticas |

## Limites

- Um primário Redis. Sem cluster, réplica ou implantação multi-região.
- Fail-open fica limitado à política `low-risk`.
- As métricas rotulam somente política e decisão. Os logs omitem tokens de identidade.
- Sem garantia de produção.

## Drill de falha

[docs/failure-drill.md](docs/failure-drill.md)

## Script de demonstração

[scripts/demo-two-clients.sh](scripts/demo-two-clients.sh) repete a sequência curl de dois clientes. É uma demonstração local. A prova determinística é o teste de integração.

## Testes

```bash
./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B verify
./mvnw -f case-studies/distributed-rate-limiter/pom.xml -B verify -Pintegration
```

Os testes de integração sobem Redis 8.10.5 com Testcontainers.
