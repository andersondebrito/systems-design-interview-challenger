# Roteiro de estudo

Doze semanas de prática para o companheiro de código. Os intervalos de capítulo abaixo são a correlação de estudo deste repositório. Este arquivo não reproduz capítulos, figuras ou exercícios do livro.

English: [README.md](README.md)

| Intervalo | Foco |
| --- | --- |
| 1–7 | Requisitos, API, capacidade |
| 8–13 | Confiabilidade distribuída |
| 14–19 | Dados |
| 20–25 | Eventos |
| 26–30 | Java e testes |
| 31–36 | Nuvem, segurança, operação |
| 37–51 | Estudos de caso |
| 52–55 | Drills de entrevista |
| 56–62 | APIs avançadas, DDD, sharding, IA, capstone |

Os índices de tema trazem o pré-requisito, o checklist, os links dos laboratórios, o exercício independente e o trade-off. Não copie o código do laboratório para a pasta do tema.

## Palavras de status

| Palavra | Significado |
| --- | --- |
| planned / planejado | O diretório ou módulo não está implementado |
| unit-tested | A verificação de unidade do módulo passou localmente |
| integration-tested | A verificação `-Pintegration` do módulo passou localmente |
| blocked | Um gate obrigatório falhou ou não foi executado |
| PASS | Um comando registrado teve sucesso |
| FAIL | Um comando registrado falhou |
| NOT RUN | O comando não foi executado |

Uma pasta ou um arquivo de teste não é um passe. Números de benchmark ficam em branco até uma execução real. Veja [convenções de evidência](../evidence/STATUS.md).

## Semanas

### Semana 1 — Capítulos 1–7

- Tema: [fundamentos](../../fundamentals/README.pt-BR.md)
- Prática: escreva um esboço de API com unidades de taxa de chegada, latência e trabalho em voo. Faça o exercício da lei de Little nesse índice.
- Revisão: todo número tem unidade; o formato de erro está nomeado; o SLO está marcado como hipotético.

### Semana 2 — Capítulos 8–13

- Tema: [sistemas distribuídos](../../distributed-systems/README.pt-BR.md)
- Prática: cenário de quorum e fencing de L05 em [labs/legacy/Labs.java](../../labs/legacy/Labs.java).
- Revisão: você consegue dizer o que uma partição minoritária não pode fazer, e por que um timeout não prova ausência de efeito colateral.

### Semana 3 — Capítulos 14–19, transações

- Tema: [bancos de dados](../../databases/README.pt-BR.md)
- Prática: nomeie uma anomalia de isolamento e o nível do PostgreSQL 18 que a impede. Use a documentação versionada ligada ali.
- Revisão: a afirmação cita PostgreSQL 18, não `/docs/current/`.

### Semana 4 — Capítulos 14–19, cache e busca

- Temas: [Redis](../../redis/README.pt-BR.md), [OpenSearch](../../opensearch/README.pt-BR.md)
- Prática: exercício de stampede de cache e exercício de ACL antes do top-k.
- Revisão: Redis não é tratado como fonte da verdade, salvo se você disser isso. Busca é uma projeção.

### Semana 5 — Capítulos 20–25

- Tema: [Kafka](../../kafka/README.pt-BR.md)
- Prática: L09 e L10 em [labs/legacy/sql_labs.py](../../labs/legacy/sql_labs.py). Complete o exercício de queda antes da marcação do outbox.
- Revisão: a entrega é at-least-once; a chave de dedup do consumidor está nomeada.

### Semana 6 — Capítulos 26–30

- Tema: [Java](../../java/README.pt-BR.md)
- Prática: L07 e L08. Escreva o teste de concorrência limitada sem `Thread.sleep`.
- Revisão: filas e permissões são limitadas; o caminho de falha libera a permissão.

### Semana 7 — Capítulos 31–36

- Temas: [Spring Boot](../../spring-boot/README.pt-BR.md), [Docker](../../docker/README.pt-BR.md), [Kubernetes](../../kubernetes/README.pt-BR.md)
- Prática: rota de reserva com timeout e orçamento de retry; reescrita de probes no índice de Kubernetes.
- Revisão: o bind é loopback; as probes não reiniciam um processo saudável porque uma dependência caiu.

### Semana 8 — Capítulos 37–43

- Tema: estudos de caso
- Prática: execute o [encurtador de URL](../../case-studies/url-shortener/README.pt-BR.md), o [limitador de taxa distribuído](../../case-studies/distributed-rate-limiter/README.pt-BR.md), a [plataforma de notificações](../../case-studies/notification-platform/README.pt-BR.md), o [agendador distribuído de jobs](../../case-studies/distributed-job-scheduler/README.pt-BR.md), as [mensagens privadas](../../case-studies/private-messaging/README.pt-BR.md) o [feed de atividade social](../../case-studies/social-activity-feed/README.pt-BR.md) e a [busca de produtos](../../case-studies/product-search/README.pt-BR.md). Escreva o dono do dado, a necessidade de consistência e o drill de falha de cada um. Os casos ainda não implementados continuam planejados.
- Revisão: o caso não começa pela receita Spring em quarentena.

### Semana 9 — Capítulos 44–51

- Tema: estudos de caso
- Prática: execute as [reservas de horário](../../case-studies/appointment-reservations/README.pt-BR.md), a [entrega de vídeo](../../case-studies/video-delivery/README.pt-BR.md), o [checkout de e-commerce](../../case-studies/ecommerce-checkout/README.pt-BR.md), a [orquestração de pagamentos](../../case-studies/payment-orchestration/README.pt-BR.md) o [livro-razão financeiro](../../case-studies/financial-ledger/README.pt-BR.md) o [recrutamento multi-inquilino](../../case-studies/multi-tenant-recruitment/README.pt-BR.md), o [despacho de corridas](../../case-studies/ride-dispatch/README.pt-BR.md) e a [ingestão de eventos](../../case-studies/event-ingestion-analytics/README.pt-BR.md). Acrescente um modelo de ameaça com as quatro perguntas da [página de threat modeling da OWASP](https://owasp.org/www-community/Threat_Modeling) (verificado em 2026-12-28).
- Revisão: as ameaças nomeiam uma mitigação ou uma aceitação explícita. Nenhum segredo fica nas notas.

### Semana 10 — Capítulos 52–55

- Tema: drills de entrevista
- Prática: 45 minutos no papel para um sistema: requisitos, API, modelo de dados, uma falha, um número com unidades.
- Revisão: outra pessoa encontra o invariante e o que você recusou construir.

### Semana 11 — Capítulos 56–59

- Temas: [padrões de projeto](../../design-patterns/README.pt-BR.md), notas de sharding em bancos
- Prática: exercício de escrita dupla versus outbox. Esboce uma chave de shard e a consulta que teria de varrer todos os shards.
- Revisão: o padrão remove uma falha nomeada. A chave de shard combina com o caminho de acesso.

### Semana 12 — Capítulos 60–62

- Temas: [inteligência artificial](../../artificial-intelligence/README.md), capstone
- Prática: L13 e L14. Execute [bancos vetoriais](../../artificial-intelligence/vector-databases/README.pt-BR.md), [RAG](../../artificial-intelligence/rag/README.pt-BR.md) e o [agente MCP](../../artificial-intelligence/mcp/README.pt-BR.md). Escreva um esboço de capstone que reutilize um laboratório existente e um módulo implementado. Não invente números de benchmark.
- Revisão: código de IA fica em `vector-databases/`, `rag/` ou `mcp/`. Modelos locais não são apresentados como recuperação de produção.

## Laboratórios existentes

O mapa L01–L14 está em [labs/README.pt-BR.md](../../labs/README.pt-BR.md). A evidência da execução local está em [2026-12-28-legacy-labs.md](../evidence/2026-12-28-legacy-labs.md). A auditoria de 2026-12-29 reexecutou o mesmo script e registrou PASS. O CI externo desse workflow está NOT RUN.

## Modelos

- [Modelo de ADR](../adrs/TEMPLATE.md)
- [Drill de falha](../templates/failure-drill.md)
- [Relatório de teste de carga](../templates/load-test-report.md)
- [Índice de diagramas](../diagrams/README.md)
