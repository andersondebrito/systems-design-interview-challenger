# Kubernetes

Study index for chapters 31–36. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Local cluster labs only. No service is exposed publicly. No Kubernetes lab has been run in this repository.

## Prerequisite

Docker and Spring Boot health endpoints.

## Concept checklist

- Use a startup probe for slow boots, a readiness probe to take traffic, and a liveness probe to restart a stuck process.
- Do not point liveness at a dependency that can fail while the process is still healthy.
- Set resource requests and limits.
- Run as non-root and drop capabilities.
- Keep secrets out of the manifest.

## Labs and projects

- Labs: No Kubernetes lab has been executed. Status: NOT RUN.
- Projects: Planned manifests under `kubernetes/` after a local cluster drill exists. No subdirectory exists yet. The quarantined example manifest is not a deployment.

## Independent exercise

An app needs 40 seconds to warm a cache. A liveness probe starts after 5 seconds and fails during warmup, so the container restarts forever. Rewrite the probe plan with startup, readiness, and liveness, and say which probe should fail if the database is down but the process can still answer health.

## Trade-off or error scenario

A liveness probe that checks the database restarts healthy pods during a database outage. Readiness can shed traffic without killing the process.

## Sources

- [Kubernetes liveness, readiness, and startup probes](https://kubernetes.io/docs/tasks/configure-pod-container/configure-liveness-readiness-startup-probes/) — verified 2026-12-28. Readiness failure removes the Pod from Service traffic. Liveness failure restarts the container.
- [Spring Boot actuator endpoints](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html) — verified 2026-12-28.

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
