# Kubernetes

Índice de estudo dos capítulos 31–36. Status: **planejado** como módulo canônico. O código executável existente é ligado abaixo e não é copiado para esta pasta.

English: [README.md](README.md)

Somente laboratórios em cluster local. Nenhum serviço é exposto publicamente. Nenhum laboratório Kubernetes foi executado neste repositório.

## Pré-requisito

Docker e endpoints de saúde do Spring Boot.

## Checklist de conceitos

- Use probe de startup para boot lento, probe de readiness para receber tráfego e probe de liveness para reiniciar um processo travado.
- Não aponte liveness para uma dependência que pode falhar enquanto o processo ainda está saudável.
- Defina requests e limits de recurso.
- Execute como non-root e remova capabilities.
- Mantenha secrets fora do manifesto.

## Laboratórios e projetos

- Laboratórios: Nenhum laboratório Kubernetes foi executado. Status: NOT RUN.
- Projetos: Manifestos planejados em `kubernetes/` depois que existir um drill em cluster local. Nenhum subdiretório existe ainda. O manifesto de exemplo em quarentena não é um deploy.

## Exercício independente

Uma aplicação precisa de 40 segundos para aquecer um cache. Uma probe de liveness começa após 5 segundos e falha no aquecimento, então o container reinicia para sempre. Reescreva o plano de probes com startup, readiness e liveness, e diga qual probe deve falhar se o banco estiver fora mas o processo ainda puder responder health.

## Trade-off ou cenário de erro

Uma probe de liveness que consulta o banco reinicia pods saudáveis durante uma queda do banco. Readiness pode tirar tráfego sem matar o processo.

## Fontes

- [Probes de liveness, readiness e startup no Kubernetes](https://kubernetes.io/docs/tasks/configure-pod-container/configure-liveness-readiness-startup-probes/) — verificado em 2026-12-28. Falha de readiness tira o Pod do tráfego do Service. Falha de liveness reinicia o container.
- [Endpoints do Actuator do Spring Boot](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html) — verificado em 2026-12-28.

Roteiro: [docs/study-roadmap/](../docs/study-roadmap/README.pt-BR.md)
