# Docker

Study index for chapters 31–36. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Local images and Compose files bound to localhost. There is no global Compose file that starts every app.

## Prerequisite

Java and Spring Boot setup from the root README.

## Concept checklist

- Pin image tags. Do not use `latest`.
- Run the application image as a non-root user.
- Publish ports on `127.0.0.1` only.
- Keep credentials in environment variables, not in the image.
- Give each app its own Compose file when that app exists.

## Labs and projects

- Labs: No Docker lab is executed yet. The quarantined recipe Compose file is documented in [labs/legacy/examples/spring-recipe/QUARANTINE.md](../labs/legacy/examples/spring-recipe/QUARANTINE.md) and must not be started as repository setup.
- Projects: Pinned image names live in [docs/adrs/0001-toolchain.md](../docs/adrs/0001-toolchain.md). Video delivery publishes PostgreSQL and Silo on loopback and includes a non-root Dockerfile: [case-studies/video-delivery](../case-studies/video-delivery/README.md). E-commerce checkout publishes PostgreSQL and Kafka on loopback: [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.md). Payment orchestration publishes PostgreSQL and Kafka on loopback: [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.md). The financial ledger publishes PostgreSQL on loopback: [case-studies/financial-ledger](../case-studies/financial-ledger/README.md). Multi-tenant recruitment publishes PostgreSQL and Kafka on loopback: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md). Ride dispatch publishes PostgreSQL and Redis on loopback: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md). Event ingestion analytics publishes PostgreSQL and Kafka on loopback: [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.md). Vector databases publish `pgvector/pgvector:1.0.0-pg18` on loopback: [artificial-intelligence/vector-databases](../artificial-intelligence/vector-databases/README.md). RAG publishes `pgvector/pgvector:1.0.0-pg18` on loopback: [artificial-intelligence/rag](../artificial-intelligence/rag/README.md). The MCP agent publishes `postgres:18.7` on loopback: [artificial-intelligence/mcp](../artificial-intelligence/mcp/README.md). The Dockerfile image build is NOT RUN.

## Independent exercise

Write a Compose service for PostgreSQL that publishes only `127.0.0.1:5432`, uses an environment password, and pins `postgres:18.7`. List what you will not put in the image.

## Trade-off or error scenario

A floating tag is convenient and can change under you. A pinned patch is reproducible and must be updated on purpose.

## Sources

- [Docker Compose documentation](https://docs.docker.com/compose/) — verified 2026-12-28.
- [Docker get started](https://docs.docker.com/get-started/) — verified 2026-12-28.

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
