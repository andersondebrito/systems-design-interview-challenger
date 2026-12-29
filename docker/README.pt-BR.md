# Docker

Guia operacional para imagens locais e arquivos Compose por aplicação. Capítulos 31–36. Isto não é um guia de implantação em produção.

English: [README.md](README.md)

Não existe uma pilha Compose global. Suba uma aplicação de cada vez. Mantenha as portas publicadas em `127.0.0.1`. Não inicie o recipe Spring em quarentena em `labs/legacy/examples/spring-recipe/`.

## Contexto de build e imagens non-root

Cada módulo implementado tem o próprio `Dockerfile`. O contexto de build é o diretório do módulo depois que o jar existe:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
./mvnw -f case-studies/url-shortener/pom.xml -B package
docker build -t url-shortener:local case-studies/url-shortener
docker image inspect url-shortener:local --format '{{.Id}} {{.RepoTags}} {{.Config.User}}'
```

O usuário de runtime esperado é `app`. O pin da imagem é `eclipse-temurin:21.0.13.1_2-jre-noble`. Não use `latest`.

A auditoria de 2026-12-29 **não** construiu essas imagens. O build permanece **NOT RUN** até um comando local registrar um digest.

## Regras de isolamento

- Um nome de projeto Compose por aplicação.
- Publique portas de dependência só em loopback.
- A porta 5432 do host pode estar ocupada. Sobrescreva `POSTGRES_HOST_PORT` e `POSTGRES_PORT`.
- Pare somente o projeto Compose que você iniciou.
- Credenciais vêm do ambiente ou dos valores sintéticos de `.env.example`.
- Os processos ligam em `127.0.0.1` por padrão.

## Exemplos Compose por aplicação

Os arquivos Compose sobem só as dependências. O processo Java sobe à parte.

| Módulo | Compose |
| --- | --- |
| Encurtador de URL | [case-studies/url-shortener/compose.yml](../case-studies/url-shortener/compose.yml) |
| Limitador de taxa | [case-studies/distributed-rate-limiter/compose.yml](../case-studies/distributed-rate-limiter/compose.yml) |
| Reservas | [case-studies/appointment-reservations/compose.yml](../case-studies/appointment-reservations/compose.yml) |
| Ingestão de eventos | [case-studies/event-ingestion-analytics/compose.yml](../case-studies/event-ingestion-analytics/compose.yml) |

## Status

- Arquivos Compose por aplicação: presentes e em loopback
- Smokes Compose selecionados em 2026-12-29: encurtador, limitador, reservas, ingestão
- Build das imagens dos módulos: **NOT RUN**
- CI externo: **NOT RUN**
