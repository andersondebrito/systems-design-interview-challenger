# Systems Design Interview Challenger — companion labs
Anderson de Brito Oliveira · Expanded edition / Edição ampliada

## Executed locally / Executado localmente

Requirements: Java 21 (source-file launcher, with compiler module) and Python 3.12 with sqlite3, Bash. No third-party dependencies. From this directory:

    bash run-tests.sh

Recorded run: OpenJDK 21.0.13.1, Python 3.12.16, SQLite 3.55.0.
17 Java, 8 SQLite and 6 Python retrieval/policy tests passed (31 total).
See test-results.txt for actual output. Tests assert correctness of local models, not production throughput, distributed guarantees, external payment rails, actual embedding quality, or MCP interoperability. No external service is contacted.

Requisitos: Java 21 (launcher de fonte, módulo compilador), Python 3.12 com sqlite3 e Bash. Sem dependências de terceiros. Na pasta, execute o mesmo comando. Foram aprovados 17 testes Java, 8 SQLite e 6 Python (31). A saída real está em test-results.txt. Testes comprovam propriedades de modelos locais, não vazão de produção, garantias distribuídas, meios de pagamento externos, qualidade real de embeddings ou interoperabilidade MCP.

| Lab | Topic / Tema | File / Arquivo |
|---|---|---|
| L01 | Booking, HTTP, concurrent replay / Reserva, HTTP, replay concorrente | Labs.java |
| L02 | Versioned cache / Cache versionado | Labs.java |
| L03 | Token bucket / Balde de tokens | Labs.java |
| L04 | Allocated quota / Quota pré-alocada | Labs.java |
| L05 | Fenced lease / Lease com fencing | Labs.java |
| L06 | Payment ambiguity (fake provider) / Pagamento incerto (provedor simulado) | Labs.java |
| L07 | Atomic in-memory transfers / Transferências em memória | Labs.java |
| L08 | Bulkhead / Isolamento de concorrência | Labs.java |
| L09 | Reservation and transaction outbox / Reserva e outbox transacional | sql_labs.py |
| L10 | Consumer dedup / Dedup consumidor | sql_labs.py |
| L11 | Keyset pagination / Paginação keyset | sql_labs.py |
| L12 | Event-time windows / Janelas | Labs.java |
| L13 | Exact cosine and ACL / Cosseno exato e ACL | ai_labs.py |
| L14 | Agent approval gate / Gate de aprovação | ai_labs.py |

## Integration recipe — NOT executed / Receita de integração — NÃO executada
spring-recipe is a starting point for Spring Boot, PostgreSQL and related infrastructure. It is not a production-ready application. Maven, Docker/containers, Java 25 and those external services were unavailable in the test environment. No claim is made that the Maven project builds or that the unrun tests pass. Validate versions, update patched dependencies, and run tests before deployment. The controller deliberately uses a constant demo caller and binds to loopback; **do not expose it** before implementing real authentication and object/tenant authorization. The sample has no expiration or cancellation logic, durable payment flow or cross-region replication.

spring-recipe é ponto de partida para Spring Boot, PostgreSQL e infraestrutura relacionada. Não está pronto para produção. Maven, contêineres, Java 25 e serviços externos não estavam disponíveis no ambiente. Não se alega que projeto Maven compila ou que testes não executados passam. Valide versões, atualize dependências corrigidas e execute testes antes de deploy. Controller usa chamador de demonstração e loopback; **não exponha** antes de autenticação e autorização reais. Não inclui expiração/cancelamento, pagamento durável ou replicação multirregional.

Proposed commands / Comandos propostos:
    cd spring-recipe
    mvn -B verify
    docker compose -f infra/compose.yml up -d
    mvn spring-boot:run
    curl -X POST http://127.0.0.1:8080/reservations -H 'Idempotency-Key: demo-key' -H 'Content-Type: application/json' -d '{"seat":"A1"}'
    docker compose -f infra/compose.yml down

Verify that Testcontainers actually starts PostgreSQL and runs all tests. Start only in isolated dev environment; compose disables OpenSearch security for local testing, uses demo DB credentials and loopback published ports, and has no persistent-volume/recovery policy. Kafka relay is disabled by default; enabling it is an experiment only; publish, crash-before-mark and downstream dedup tests are still required. Redis script is a fixed-window recipe, not L03's token bucket. Search mapping is a starting schema only, no implemented index worker. Kubernetes skeleton is not a deployed or secured stack. Replace images, secrets, network policy and identity before use. Actuator metrics endpoints are demonstration only, not a configured monitoring system.

Verifique se Testcontainers inicia PostgreSQL e executa todos testes. Use apenas ambiente de desenvolvimento isolado; compose desativa segurança OpenSearch localmente, usa credenciais demo, portas loopback e não tem política de volumes/recuperação. Relay Kafka desativado por padrão; ativá-lo é experimento, faltam testes de publicação, falha antes de marcação e dedup consumidor. Script Redis é janela fixa, não token bucket de L03. Mapping de busca é schema inicial, sem worker implementado. Kubernetes é esqueleto, não stack implantada/segura. Substitua imagens, secrets, rede e identidade. Actuator demonstra endpoints, não monitoramento configurado.

## Strong portfolio checklist / Checklist para portfólio
- [ ] Run proposed tests with actual infrastructure; collect evidence / Execute testes propostos com infraestrutura real; colete evidências.
- [ ] Implement and test relay duplicate delivery with Kafka and transactional consumer / Implemente e teste reentrega Kafka e consumidor transacional.
- [ ] Implement Redis token bucket with atomic update and real concurrency tests / Implemente token bucket Redis e testes concorrentes reais.
- [ ] Implement OpenSearch index projection with versions, deletion and ACL / Implemente projeção com versões, exclusão e ACL.
- [ ] Add actual auth, quotas, lifecycle and secrets; run security review / Adicione autenticação, quotas, ciclo de vida e secrets; revise segurança.
- [ ] Run Java 25 CI, real integration, load and failover tests / Execute CI Java 25, integração real, carga e failover.
- [ ] Publish repository only after reviewing source, ownership and results / Publique repositório só após revisar fonte, propriedade e resultados.
