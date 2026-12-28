# Laboratórios

Os modelos locais herdados ficam em [legacy/](legacy/). Os projetos canônicos continuam **planejados**. Os números de capítulo do livro estão `UNRESOLVED`.

English: [README.md](README.md)

## Executar os laboratórios que já rodaram

Requisitos: JDK 21 (o launcher `java` precisa incluir o compilador e `jdk.httpserver`), Python 3.12 ou mais novo com o módulo padrão `sqlite3`, e Bash. O script chama `python3` e `java`. Não há pacotes de terceiros.

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
shim="$(mktemp -d)"
ln -s "$(command -v python3.12)" "$shim/python3"
export PATH="$JAVA_HOME/bin:$shim:$PATH"
java -version
python3 --version
python3 -c 'import sqlite3; print("SQLite", sqlite3.sqlite_version)'
bash labs/legacy/run-tests.sh
rm -rf "$shim"
```

No GitHub Actions, `actions/setup-java` e `actions/setup-python` colocam Java 21 e Python 3.12 no `PATH`. O workflow executa `bash run-tests.sh` com diretório de trabalho `labs/legacy`.

O log histórico é [legacy/test-results.txt](legacy/test-results.txt). Ele não é um resultado atual de CI. A execução local atual está em [../docs/evidence/2026-12-28-legacy-labs.md](../docs/evidence/2026-12-28-legacy-labs.md).

## Limites dos modelos locais

Esses testes verificam comportamento em processo ou em SQLite local. Eles não medem vazão de produção, consenso distribuído, uma rede de pagamento real, qualidade de embeddings, busca aproximada de vizinhos ou interoperabilidade MCP. Nenhum serviço externo é contactado.

## Catálogo

| Lab | O que o modelo local verifica | Fonte | Capítulo | Projeto canônico | Status |
| --- | --- | --- | --- | --- | --- |
| L01 | Um vencedor na reserva, replay por chamador e conflito HTTP em loopback | `legacy/Labs.java` | `UNRESOLVED` | serviço de reserva em `spring-boot/` | Planejado. Modelo legado implementado |
| L02 | Cache versionado rejeita preenchimento obsoleto | `legacy/Labs.java` | `UNRESOLVED` | `redis/` | Planejado. Modelo legado implementado |
| L03 | Balde de tokens em memória com relógio injetado | `legacy/Labs.java` | `UNRESOLVED` | `redis/` | Planejado. Modelo legado implementado. O script Redis em quarentena é janela fixa, não este balde |
| L04 | Quota regional pré-alocada | `legacy/Labs.java` | `UNRESOLVED` | `distributed-systems/` | Planejado. Modelo legado implementado |
| L05 | Lease com fencing rejeita dono expirado | `legacy/Labs.java` | `UNRESOLVED` | `distributed-systems/` | Planejado. Modelo legado implementado |
| L06 | Resultado ambíguo de pagamento com provedor falso | `legacy/Labs.java` | `UNRESOLVED` | `case-studies/` | Planejado. Somente falso |
| L07 | Transferência atômica em memória e overflow | `legacy/Labs.java` | `UNRESOLVED` | `java/` | Planejado. Modelo legado implementado |
| L08 | Saturação e liberação do bulkhead | `legacy/Labs.java` | `UNRESOLVED` | `microservices/` | Planejado. Modelo legado implementado |
| L09 | Reserva e outbox transacional em SQLite | `legacy/sql_labs.py` | `UNRESOLVED` | `databases/` e `kafka/` | Planejado. Somente modelo SQLite |
| L10 | Dedup do consumidor e falha antes do commit | `legacy/sql_labs.py` | `UNRESOLVED` | `kafka/` | Planejado. Somente modelo SQLite |
| L11 | Paginação keyset com timestamps iguais | `legacy/sql_labs.py` | `UNRESOLVED` | `databases/` | Planejado. Somente modelo SQLite |
| L12 | Janelas por tempo de evento, duplicatas e atraso | `legacy/Labs.java` | `UNRESOLVED` | `kafka/` | Planejado. Modelo legado implementado |
| L13 | Ordem de cosseno exato e filtros de tenant e exclusão | `legacy/ai_labs.py` | `UNRESOLVED` | `artificial-intelligence/vector-databases/` e `artificial-intelligence/rag/` | Planejado. Vetores locais exatos |
| L14 | Gate de aprovação para valor, expiração, tenant e replay | `legacy/ai_labs.py` | `UNRESOLVED` | `artificial-intelligence/mcp/` | Planejado. Sem servidor MCP |

## Quarentena

[legacy/examples/spring-recipe/](legacy/examples/spring-recipe/) é um esboço Spring Boot 3.5 não executado. Não está registrado no POM raiz. A senha de demonstração não foi importada para configuração de deploy. Não inicie o Compose, a imagem ou o manifesto Kubernetes.

O workflow original do GitHub fica em [legacy/examples/original-workflow/test.yml](legacy/examples/original-workflow/test.yml). O workflow ativo é [.github/workflows/legacy-labs.yml](../.github/workflows/legacy-labs.yml).
