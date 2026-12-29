# Sistemas distribuídos

Índice de estudo dos capítulos 8–13. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Replicação, partições, leases e falha. Os modelos locais ficam nos laboratórios legados. Nenhum cluster distribuído está implementado nesta pasta.

## Pré-requisito

Fundamentos, capítulos 1–7.

## Checklist de conceitos

- Declare o modelo de falha: queda, timeout ou partição.
- Distinga CAP durante uma partição de PACELC, latência versus consistência, quando o sistema está saudável.
- Escreva as premissas de quorum: número de réplicas, quorum de leitura, quorum de escrita e o que acontece com a minoria.
- Use um token de fencing para que um dono expirado não escreva depois da tomada.
- Limite retries com orçamento, backoff e falha terminal. Um timeout não prova que o lado remoto não fez nada.

## Laboratórios e projetos

- Laboratórios: L04 quota, L05 lease com fencing e L08 bulkhead em [labs/legacy/Labs.java](../labs/legacy/Labs.java). L05 continua um modelo educacional de lease e não prova a expiração de retenção no serviço de reservas nem o fencing do sink no agendador.
- Projetos: O limitador de taxa distribuído é o caso canônico de uma decisão de admissão compartilhada: [case-studies/distributed-rate-limiter](../case-studies/distributed-rate-limiter/README.pt-BR.md). As reservas de horário expiram retenções a partir de um relógio injetado: [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.pt-BR.md). O agendador distribuído reivindica execuções vencidas no PostgreSQL e confere o fencing no sink de efeito: [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.pt-BR.md). O feed de atividade social documenta a consistência eventual entre o aceite do post e a visibilidade no feed do seguidor: [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.pt-BR.md). O recrutamento multi-inquilino grava uma cota de candidaturas por inquilino: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.pt-BR.md). O despacho de corridas faz fencing das ofertas com um token de geração: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.pt-BR.md). L04 continua um modelo educacional de quota, não esses serviços. L05 continua um modelo educacional de lease, não o fencing da oferta de despacho.

## Exercício independente

Três réplicas guardam um mapa de assentos. Você exige W=2 e R=2. Uma partição deixa uma réplica sozinha. Diga qual lado pode aceitar escrita, qual lado deve recusar e por que um timeout do cliente no lado majoritário ainda precisa de retry idempotente.

## Trade-off ou cenário de erro

CAP pergunta o que se abre mão quando ocorre uma partição. PACELC acrescenta a escolha no caminho saudável: menor latência ou consistência mais forte. Um sistema pode ser disponível e consistente dentro de um datacenter e ainda escolher latência em vez de consistência entre regiões.

## Fontes

- [Gilbert e Lynch, Perspectives on the CAP Theorem](https://groups.csail.mit.edu/tds/papers/Gilbert/Brewer2.pdf) — verificado em 2026-12-28.
- [Brewer, keynote PODC 2000](https://www.cs.berkeley.edu/~brewer/cs262b-2004/PODC-keynote.pdf) — verificado em 2026-12-28 após redirecionamento.
- [Abadi, nota PACELC](https://dbmsmusings.blogspot.com/2010/04/problems-with-cap-and-yahoos-little.html) — verificado em 2026-12-28.

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
