# Padrões de projeto

Índice de estudo dos capítulos 56–62. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Use um padrão somente quando ele remove uma falha ou um acoplamento concreto. Esta pasta guarda notas de estudo, não um catálogo de padrões copiado do livro.

## Pré-requisito

Java, capítulos 26–30, e as semanas de dados e eventos.

## Checklist de conceitos

- Nomeie o invariante que o padrão protege.
- Prefira uma regra de domínio a uma anotação de framework quando a regra precisa valer sem Spring.
- Mantenha adapters na fronteira. Não vaze tipos HTTP ou SQL para o domínio.
- Recuse um padrão que adiciona um salto de rede sem uma história de falha.
- Registre a alternativa recusada em um ADR.

## Laboratórios e projetos

- Laboratórios: L06 provedor falso de pagamento e L14 gate de aprovação mostram fakes de fronteira. Fontes: [labs/legacy/Labs.java](../labs/legacy/Labs.java), [labs/legacy/ai_labs.py](../labs/legacy/ai_labs.py).
- Projetos: Estudos de caso canônicos ficam em [case-studies/](../case-studies/README.pt-BR.md). O recrutamento multi-inquilino usa outbox transacional e autorização de inquilino no servidor: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md). Os bancos vetoriais mantêm o embedding atrás de uma interface de provedor e filtram ACL em SQL antes do ranking: [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.pt-BR.md). O RAG mantém a resposta atrás de uma interface de provedor, trata o texto recuperado como dado não confiável e devolve citações ou abstenção: [artificial-intelligence/rag](../artificial-intelligence/rag/README.pt-BR.md). O agente MCP mantém a execução de ferramentas atrás de uma allowlist e de um gate de aprovação independente: [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.pt-BR.md).

## Exercício independente

Uma escrita de reserva precisa atualizar uma linha e avisar um índice de busca. Esboce dois desenhos: escrita dupla na thread da requisição e outbox transacional. Para cada um, descreva a janela de queda e a duplicata que o consumidor precisa tolerar.

## Trade-off ou cenário de erro

Um outbox torna o banco a fonte da verdade e aceita entrega at-least-once. A escrita dupla parece mais simples e pode confirmar a linha e perder o evento.

## Fontes

- Contrato do repositório para outbox e idempotência: [AGENTS.md](../AGENTS.md).
- [Modelo de ADR](../docs/adrs/TEMPLATE.md).

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
