# OpenSearch

Índice de estudo dos capítulos 14–19, 56–62. Status: **somente índice**. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Indexação, busca e filtros de autorização. A imagem pinada é `opensearchproject/opensearch:3.10.1`. O uso canônico de OpenSearch vive no estudo de caso de busca de produtos ligado abaixo. Esta pasta continua um índice.

## Pré-requisito

Bancos de dados e fundamentos de autorização.

## Checklist de conceitos

- Trate o índice de busca como projeção, não como fonte da verdade.
- Aplique filtros de tenant e ACL antes de devolver hits.
- Versione documentos para que uma atualização atrasada não reviva um registro excluído.
- Mantenha mappings explícitos.
- Não desative segurança fora de um experimento local isolado.

## Laboratórios e projetos

- Laboratórios: L13 cosseno exato e ACL em [labs/legacy/ai_labs.py](../labs/legacy/ai_labs.py). Esse laboratório é um modelo em processo, não OpenSearch.
- Projetos: A busca de produtos guarda o catálogo no PostgreSQL e o projeta no OpenSearch por um outbox Kafka: [case-studies/product-search](../case-studies/product-search/README.pt-BR.md). Trabalho de vetores e RAG fica em [artificial-intelligence/](../artificial-intelligence/README.md). L13 continua um modelo em processo, não esse serviço.

## Exercício independente

Uma consulta devolve os 10 vetores do topo e depois remove documentos que o chamador não pode ler. O hit autorizado está na posição 11. Explique por que o pós-filtro pode devolver uma página vazia e escreva a regra de filtro que precisa rodar antes do corte top-k.

## Trade-off ou cenário de erro

Filtrar depois da recuperação é mais simples e pode esconder resultados autorizados. Filtrar antes exige que o índice ou o scorer conheça a ACL.

## Fontes

- [Documentação do OpenSearch](https://docs.opensearch.org/latest/) — verificado em 2026-12-28. A busca de produtos pina `opensearchproject/opensearch:3.10.1` e `org.opensearch.client:opensearch-java:3.10.0`. A evidência local de integração está em [docs/evidence/2026-12-28-product-search.md](../docs/evidence/2026-12-28-product-search.md).

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
