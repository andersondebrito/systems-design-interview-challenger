# Spring Boot

Study index for chapters 1–7, 31–36, 56–62. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

HTTP APIs on the repository baseline: Spring Boot 4.2.1, Java 21, loopback bind, Problem Details, and health probes. No application module is registered yet.

## Prerequisite

Fundamentals and Java.

## Concept checklist

- Version routes under `/api/v1` and validate input.
- Return consistent Problem Details and a correlation ID.
- Bind to loopback. Keep synthetic users explicit.
- Expose health and readiness. Do not publish debug endpoints.
- Keep the OpenAPI spec aligned with tests.

## Labs and projects

- Labs: L01 HTTP replay in [labs/legacy/Labs.java](../labs/legacy/Labs.java). The Spring recipe is quarantined and NOT RUN: [labs/legacy/examples/spring-recipe/QUARANTINE.md](../labs/legacy/examples/spring-recipe/QUARANTINE.md).
- Projects: Planned module: a booking service under `spring-boot/`. That module does not exist yet, so it is not linked as a directory.

## Independent exercise

Design `POST /api/v1/reservations` with an `Idempotency-Key`. List the status codes for create, replay, payload conflict, and validation failure. State the timeout you would set on the outbound dependency and the retry budget.

## Trade-off or error scenario

A generous client timeout waits for a slow success. A short timeout plus retry needs idempotency, or the second attempt can create a second reservation.

## Sources

- [Spring Boot 4.2.1 system requirements](https://docs.spring.io/spring-boot/4.2.1/system-requirements.html) — verified 2026-12-28. Java 17 through 27.
- [Spring Boot actuator endpoints](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html) — verified 2026-12-28. The versioned path `/4.2.1/reference/actuator/endpoints.html` redirected here.
- [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457.html) — verified 2026-12-28.

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
