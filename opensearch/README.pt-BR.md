# OpenSearch

Índice de estudo dos capítulos 14–19, 56–62. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Indexação, busca e filtros de autorização. A imagem pinada para trabalho futuro é `opensearchproject/opensearch:3.10.1`. Nenhum módulo de busca está implementado aqui.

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
- Projetos: Módulo de busca planejado em `opensearch/`. Trabalho de vetores e RAG fica em [artificial-intelligence/](../artificial-intelligence/README.md). Nenhum subdiretório de busca existe ainda.

## Exercício independente

Uma consulta devolve os 10 vetores do topo e depois remove documentos que o chamador não pode ler. O hit autorizado está na posição 11. Explique por que o pós-filtro pode devolver uma página vazia e escreva a regra de filtro que precisa rodar antes do corte top-k.

## Trade-off ou cenário de erro

Filtrar depois da recuperação é mais simples e pode esconder resultados autorizados. Filtrar antes exige que o índice ou o scorer conheça a ACL.

## Fontes

- [Documentação do OpenSearch](https://docs.opensearch.org/latest/) — verificado em 2026-12-28. Esta é a página atual da documentação, não um pin do comportamento 3.10.1. Afirmações de mapping específicas de versão ficam não verificadas até um módulo piná-las.

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
