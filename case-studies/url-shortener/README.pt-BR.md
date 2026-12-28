# Encurtador de URL

Estudo de caso canônico de um único serviço Spring Boot. Capítulos: 37 primeiro, depois 5, 10 e 17. Os laboratórios L02 e L11 são apenas modelos educacionais. Eles não provam o cache nem a paginação deste serviço.

English: [README.md](README.md)

## O que faz

- `POST /api/v1/links` cria um código curto para um destino `http` ou `https`. Um alias opcional é único entre donos.
- `GET /r/{code}` devolve `302` com `Cache-Control: private, no-store`. Código ausente devolve `404`. Código expirado ou aposentado devolve `410`.
- `GET /api/v1/links` lista os links do dono autenticado com paginação keyset.
- `PUT /api/v1/links/{code}` troca o destino quando `If-Match` traz a versão atual.
- `DELETE /api/v1/links/{code}` aposenta o link e apaga a chave no Redis.

O serviço não busca nem faz unfurl do destino. Ele é um redirecionador aberto autenticado. Não o publique em um host público confiável sem revisão de abuso. A criação tem limite de taxa por processo. Os logs registram código, dono e host do destino. Eles não registram o destino completo.

## Subida

Java 21, Docker e o Maven Wrapper do repositório.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/url-shortener
docker compose up -d
export POSTGRES_PASSWORD=url-shortener-local-only
export URL_SHORTENER_OWNER_A_PASSWORD=replace-local-owner-a
export URL_SHORTENER_OWNER_B_PASSWORD=replace-local-owner-b
../../mvnw -f pom.xml -B spring-boot:run
```

O processo escuta em `127.0.0.1:8080`. Ele recusa subir se a senha de um dono estiver em branco. O Compose publica PostgreSQL e Redis somente em loopback. Se a porta 5432 do host já estiver ocupada, defina `POSTGRES_HOST_PORT` e `POSTGRES_PORT` para uma porta livre.

Saúde: `GET /actuator/health`. A readiness verifica o banco. A saúde do Redis aparece e não é exigida na readiness, porque o redirect cai para o PostgreSQL.

OpenAPI: `GET /v3/api-docs`.

## Exemplos sintéticos

```bash
curl -sS -u owner-a:replace-local-owner-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: create-docs-1' \
  -d '{"destination":"https://example.com/docs","alias":"docs"}' \
  http://127.0.0.1:8080/api/v1/links

curl -sSI http://127.0.0.1:8080/r/docs

curl -sS -u owner-a:replace-local-owner-a \
  'http://127.0.0.1:8080/api/v1/links?limit=20'

curl -sS -u owner-a:replace-local-owner-a -X DELETE \
  http://127.0.0.1:8080/api/v1/links/docs
```

`X-Redirect-Source` vale `cache` ou `database`.

## Contexto

```mermaid
flowchart LR
  Cliente --> API[Encurtador em loopback]
  API --> PG[(PostgreSQL)]
  API --> Redis[(Cache Redis)]
```

## Criação e redirect

```mermaid
sequenceDiagram
  participant C as Cliente
  participant A as API
  participant P as PostgreSQL
  participant R as Redis
  C->>A: POST /api/v1/links
  A->>P: insere código único
  A->>R: apaga chave negativa
  A-->>C: 201 código e expiração
  C->>A: GET /r/code
  A->>R: leitura read-through
  alt cache miss
    A->>P: carrega o link
    A->>R: grava com TTL
  end
  A-->>C: 302 Location
```

## Premissas

Estes números são premissas hipotéticas de estudo. Eles não são medições.

| Item | Premissa |
| --- | --- |
| Taxa de criação | Rajada de 20 por dono, reposição de 2 por segundo, local ao processo |
| Mistura de redirect | A maioria das leituras é de códigos existentes |
| SLO local | Um redirect em loopback não tem alvo público de disponibilidade |
| Custo | Um PostgreSQL e um Redis locais. Nenhuma conta de nuvem é estimada |
| Janela de cache obsoleto | No máximo 30 segundos se a invalidação falhar |
| Cache negativo | 2 segundos |

## Trade-offs

Veja [docs/adr-0001-ids-and-redirects.md](docs/adr-0001-ids-and-redirects.md). Códigos aleatórios versus IDs determinísticos, e 302 com `no-store` versus 301 cacheável, são as decisões registradas. Sharding e CDN são apenas notas de desenho.

## Limites

- Um processo. O limitador de taxa não é compartilhado entre instâncias.
- Redis é cache. PostgreSQL é o dono do link.
- Sem analytics de clique, domínio customizado ou varredura de malware.
- Sem garantia de produção.

## Drill de falha

[docs/failure-drill.md](docs/failure-drill.md)

## Script de carga

[perf/k6-create-read.js](perf/k6-create-read.js) é ilustrativo. Ele não foi executado, salvo se o arquivo de evidência disser o contrário. Não o trate como resultado de capacidade.

## Testes

```bash
./mvnw -f case-studies/url-shortener/pom.xml -B verify
./mvnw -f case-studies/url-shortener/pom.xml -B verify -Pintegration
```

Os testes de integração sobem PostgreSQL 18.7 e Redis 8.10.5 com Testcontainers.
