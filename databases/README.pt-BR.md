# Bancos de dados

Índice de estudo dos capítulos 14–19. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Modelagem SQL, isolamento, índices e paginação. A imagem local pinada para módulos futuros é PostgreSQL 18.7. Nenhum módulo de banco está implementado aqui.

## Pré-requisito

Fundamentos.

## Checklist de conceitos

- Escreva constraints e índices explícitos. Não deixe um ORM mutar o schema.
- Escolha o nível de isolamento para a anomalia que precisa impedir.
- Use migrações Flyway versionadas quando um módulo SQL existir.
- Prefira paginação keyset em feeds estáveis. A paginação por offset deriva quando linhas são inseridas.
- Mantenha a fronteira da transação em torno do invariante, inclusive a linha de outbox quando eventos forem necessários.

## Laboratórios e projetos

- Laboratórios: L09 outbox, L10 dedup e L11 paginação keyset em [labs/legacy/sql_labs.py](../labs/legacy/sql_labs.py). Esses testes usam SQLite, não PostgreSQL.
- Projetos: O encurtador de URL grava links no PostgreSQL com Flyway, restrições e paginação keyset: [case-studies/url-shortener](../case-studies/url-shortener/README.pt-BR.md). As reservas de horário gravam horários, retenções, idempotência, outbox e inbox no PostgreSQL: [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.pt-BR.md). A plataforma de notificações grava comandos, preferências, tentativas, outbox, inbox e dead letters no PostgreSQL: [case-studies/notification-platform](../case-studies/notification-platform/README.pt-BR.md). O agendador distribuído grava agendamentos, execuções, leases, gerações de fencing e efeitos no PostgreSQL: [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.pt-BR.md). As mensagens privadas gravam conversas, sequências, histórico keyset, marcas de leitura, outbox e inbox no PostgreSQL: [case-studies/private-messaging](../case-studies/private-messaging/README.pt-BR.md). O feed de atividade social grava follows, posts, linhas da inbox, jobs de fan-out, outbox e inbox do consumidor no PostgreSQL: [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.pt-BR.md). A busca de produtos grava contas, produtos, idempotência, estado da projeção, outbox, inbox e dead letters no PostgreSQL: [case-studies/product-search](../case-studies/product-search/README.pt-BR.md). A entrega de vídeo grava metadados do asset, idempotência, outbox e jobs processados no PostgreSQL: [case-studies/video-delivery](../case-studies/video-delivery/README.pt-BR.md). O checkout de e-commerce grava snapshots do pedido, reservas de estoque, intenções de pagamento falso, passos da saga, outbox e inbox no PostgreSQL: [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.pt-BR.md). A orquestração de pagamentos grava pagamentos, tentativas, operações do provedor, idempotência, outbox, inbox e recibos de webhook no PostgreSQL: [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.pt-BR.md). O livro-razão financeiro grava diários imutáveis, entradas com sinal, projeções de saldo bloqueadas e histórico keyset da conta no PostgreSQL: [case-studies/financial-ledger](../case-studies/financial-ledger/README.pt-BR.md). O recrutamento multi-inquilino grava vagas, candidaturas, histórico, auditoria, outbox e inbox em esquema compartilhado com chaves `tenant_id` no PostgreSQL: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md). O despacho de corridas grava motoristas, localizações, corridas e índices únicos de atribuição no PostgreSQL: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md). A ingestão de eventos grava eventos aceitos, outbox, inbox, watermarks e agregados de janela no PostgreSQL: [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.pt-BR.md). Os bancos vetoriais gravam documentos, chunks, arrays de ACL e embeddings `vector(8)` no PostgreSQL com pgvector: [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.pt-BR.md). O RAG grava documentos de conhecimento, chunks estáveis, arrays de ACL e embeddings `vector(8)` no PostgreSQL com pgvector: [artificial-intelligence/rag](../artificial-intelligence/rag/README.pt-BR.md). O agente MCP grava tickets sintéticos, ações, aprovações de uso único e eventos de auditoria no PostgreSQL: [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.pt-BR.md). Não há uma segunda cópia desse código em `databases/`.

## Exercício independente

Um feed é ordenado por `(created_at DESC, id DESC)`. O cliente lê a primeira página, depois uma linha mais nova é inserida, e o cliente pede a página seguinte com a última chave vista. Mostre por que um cursor keyset não repete nem pula as linhas mais antigas, e cite um caso em que a linha nova deve aparecer só em uma primeira página nova.

## Trade-off ou cenário de erro

Read Committed evita dirty reads e ainda permite nonrepeatable reads. Serializable impede anomalias de serialização e pode abortar uma transação que precisa ser repetida.

## Fontes

- [Isolamento de transação no PostgreSQL 18](https://www.postgresql.org/docs/18/transaction-iso.html) — verificado em 2026-12-28. Isso corresponde à linha da imagem pinada `postgres:18.7`. `/docs/current/` resolveu para PostgreSQL 19 no mesmo dia, então a fonte da afirmação é a documentação versionada 18.

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
