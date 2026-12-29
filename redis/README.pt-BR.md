# Redis

Índice de estudo dos capítulos 14–19. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Cache, contadores e controle de stampede. A imagem pinada é `redis:8.10.5`. O uso canônico de Redis fica nos estudos de caso ligados abaixo. Esta pasta continua um índice.

## Pré-requisito

Bancos de dados.

## Checklist de conceitos

- Decida se o Redis é cache ou fonte da verdade.
- Versione entradas de cache para que um preenchimento obsoleto não sobrescreva uma invalidação mais nova.
- Proteja uma chave quente de stampede com um único preenchedor ou um lock curto com TTL.
- Defina TTLs e limites de memória.
- Não trate o script de janela fixa em quarentena como token bucket.

## Laboratórios e projetos

- Laboratórios: L02 cache versionado e L03 token bucket em [labs/legacy/Labs.java](../labs/legacy/Labs.java). O arquivo Lua da receita em quarentena é janela fixa e está NOT RUN.
- Projetos: O encurtador de URL usa Redis como cache read-through com TTL e invalidação: [case-studies/url-shortener](../case-studies/url-shortener/README.pt-BR.md). O limitador de taxa distribuído guarda token buckets no Redis com um script Lua: [case-studies/distributed-rate-limiter](../case-studies/distributed-rate-limiter/README.pt-BR.md). O feed de atividade social guarda só a primeira página e reautoriza no acerto: [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.pt-BR.md). O despacho de corridas usa GEO do Redis como índice derivado de motoristas próximos e recorre ao PostgreSQL: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md). L02 e L03 continuam modelos em memória, não esses serviços.

## Exercício independente

A chave de uma página de produto expira e 200 requisições erram ao mesmo tempo. Cada miss consulta o banco. Desenhe um preenchimento single-flight: quem carrega, o que os outros esperam e o que acontece se o preenchedor cair antes de gravar o cache.

## Trade-off ou cenário de erro

Um TTL longo reduz carga no banco e serve dado obsoleto. Um TTL curto mantém o dado mais fresco e aumenta o risco de stampede se os preenchimentos não forem agrupados.

## Fontes

- [Documentação de desenvolvimento do Redis](https://redis.io/docs/latest/develop/) — verificado em 2026-12-28.
- [Licenças do Redis](https://redis.io/legal/licenses/) — Redis Open Source 8 tem tri-licença. Veja [docs/THIRD-PARTY.md](../docs/THIRD-PARTY.md).

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
