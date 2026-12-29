# Laboratórios

Os modelos locais herdados ficam em [legacy/](legacy/). Os intervalos de capítulo seguem o [roteiro de estudo](../docs/study-roadmap/README.pt-BR.md). O encurtador de URL está implementado em [case-studies/url-shortener](../case-studies/url-shortener/README.pt-BR.md). O limitador de taxa distribuído está implementado em [case-studies/distributed-rate-limiter](../case-studies/distributed-rate-limiter/README.pt-BR.md). As reservas de horário estão implementadas em [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.pt-BR.md). A plataforma de notificações está implementada em [case-studies/notification-platform](../case-studies/notification-platform/README.pt-BR.md). O agendador distribuído de jobs está implementado em [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.pt-BR.md). As mensagens privadas estão implementadas em [case-studies/private-messaging](../case-studies/private-messaging/README.pt-BR.md). O feed de atividade social está implementado em [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.pt-BR.md). A busca de produtos está implementada em [case-studies/product-search](../case-studies/product-search/README.pt-BR.md). A entrega de vídeo está implementada em [case-studies/video-delivery](../case-studies/video-delivery/README.pt-BR.md). O checkout de e-commerce está implementado em [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.pt-BR.md). A orquestração de pagamentos está implementada em [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.pt-BR.md). O livro-razão financeiro está implementado em [case-studies/financial-ledger](../case-studies/financial-ledger/README.pt-BR.md). O recrutamento multi-inquilino está implementado em [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md). O despacho de corridas está implementado em [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md). A ingestão de eventos está implementada em [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.pt-BR.md). L01, L02, L03, L04, L05, L06, L07, L08, L09, L10, L11 e L12 continuam modelos educacionais e não provam esses serviços.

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

O log histórico é [legacy/test-results.txt](legacy/test-results.txt). Ele não é um resultado atual de CI. A primeira execução local registrada está em [../docs/evidence/2026-12-28-legacy-labs.md](../docs/evidence/2026-12-28-legacy-labs.md). A auditoria de 2026-12-29 reexecutou o script e registrou PASS em [../docs/evidence/2026-12-29-repository-audit.md](../docs/evidence/2026-12-29-repository-audit.md).

## Limites dos modelos locais

Esses testes verificam comportamento em processo ou em SQLite local. Eles não medem vazão de produção, consenso distribuído, uma rede de pagamento real, qualidade de embeddings, busca aproximada de vizinhos ou interoperabilidade MCP. Nenhum serviço externo é contactado.

## Catálogo

| Lab | O que o modelo local verifica | Fonte | Capítulo | Projeto canônico | Status |
| --- | --- | --- | --- | --- | --- |
| L01 | Um vencedor na reserva, replay por chamador e conflito HTTP em loopback | `legacy/Labs.java` | 1–7 | serviço de reserva em `spring-boot/` | Planejado. Modelo legado implementado |
| L02 | Cache versionado rejeita preenchimento obsoleto | `legacy/Labs.java` | 14–19 | `redis/` | Planejado. Modelo legado implementado |
| L03 | Balde de tokens em memória com relógio injetado | `legacy/Labs.java` | 1–7, 14–19 | `redis/` | Planejado. Modelo legado implementado. O script Redis em quarentena é janela fixa, não este balde |
| L04 | Quota regional pré-alocada | `legacy/Labs.java` | 8–13 | [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md) | O módulo de recrutamento grava uma cota por inquilino. O modelo legado continua educacional |
| L05 | Lease com fencing rejeita dono expirado | `legacy/Labs.java` | 8–13 | [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md) | O módulo de despacho faz fencing das ofertas com um token de geração. O modelo legado continua educacional |
| L06 | Resultado ambíguo de pagamento com provedor falso | `legacy/Labs.java` | 8–13, 37–51 | [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.pt-BR.md) | Módulo de pagamento implementado. O checkout também usa a mesma ambiguidade educacional. O falso legado continua educacional |
| L07 | Transferência atômica em memória e overflow | `legacy/Labs.java` | 26–30 | [case-studies/financial-ledger](../case-studies/financial-ledger/README.pt-BR.md) | Módulo do livro-razão implementado. O modelo legado em memória continua educacional |
| L08 | Saturação e liberação do bulkhead | `legacy/Labs.java` | 8–13 | [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md) | O módulo de despacho limita a busca próxima. O modelo legado continua educacional |
| L09 | Reserva e outbox transacional em SQLite | `legacy/sql_labs.py` | 14–19, 20–25 | [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md) | O módulo de recrutamento usa outbox PostgreSQL. O modelo SQLite continua educacional |
| L10 | Dedup do consumidor e falha antes do commit | `legacy/sql_labs.py` | 20–25 | [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.pt-BR.md) | O módulo de analytics faz dedup da inbox Kafka. O modelo SQLite continua educacional |
| L11 | Paginação keyset com timestamps iguais | `legacy/sql_labs.py` | 14–19 | [case-studies/financial-ledger](../case-studies/financial-ledger/README.pt-BR.md) | Os módulos do livro-razão e do recrutamento usam leituras keyset no PostgreSQL. O modelo SQLite continua educacional |
| L12 | Janelas por tempo de evento, duplicatas e atraso | `legacy/Labs.java` | 20–25 | [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.pt-BR.md) | O módulo de analytics aplica janelas tumbling UTC e lateness permitida. O modelo legado continua educacional |
| L13 | Ordem de cosseno exato e filtros de tenant e exclusão | `legacy/ai_labs.py` | 56–62 | [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.pt-BR.md) e [artificial-intelligence/rag](../artificial-intelligence/rag/README.pt-BR.md) | Módulos de bancos vetoriais e RAG implementados. L13 continua um modelo educacional em processo |
| L14 | Gate de aprovação para valor, expiração, tenant e replay | `legacy/ai_labs.py` | 31–36, 56–62 | [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.pt-BR.md) | Módulo MCP implementado. L14 continua um modelo educacional em processo |

## Quarentena

[legacy/examples/spring-recipe/](legacy/examples/spring-recipe/) é um esboço Spring Boot 3.5 não executado. Não está registrado no POM raiz. A senha de demonstração não foi importada para configuração de deploy. Não inicie o Compose, a imagem ou o manifesto Kubernetes.

O workflow original do GitHub fica em [legacy/examples/original-workflow/test.yml](legacy/examples/original-workflow/test.yml). O workflow ativo é [.github/workflows/legacy-labs.yml](../.github/workflows/legacy-labs.yml).
