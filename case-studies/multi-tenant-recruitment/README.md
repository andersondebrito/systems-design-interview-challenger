# Multi-tenant recruitment

Canonical case study for a fictional multi-tenant recruitment workflow. Chapters: 49 primary, then 20, 33, 56, and 57. Labs L04, L09, L10, and L11 are educational models. They do not prove this service's PostgreSQL schemas, tenant isolation, Kafka relay, or keyset reads.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

This is a modular monolith. Tenants, jobs, and candidates are synthetic. There is no automated ranking or selection, no real PII, and no employer schema.

## What it does

- `POST /api/v1/jobs` creates a job. `Idempotency-Key` is required.
- `POST /api/v1/jobs/{id}/applications` adds a synthetic candidate application. `Idempotency-Key` is required.
- `GET /api/v1/applications?cursor=&status=&limit=` lists the caller's tenant with keyset pagination and a tenant-scoped count.
- `PATCH /api/v1/applications/{id}/status` changes pipeline status. `If-Match` must carry the current version.
- `GET /api/v1/applications/{id}/history` returns the tenant-scoped history.
- Tenant-admin routes: `GET /api/v1/ops/audit`, `POST /api/v1/ops/retention`, `GET /api/v1/ops/diagnostics`.

States: `APPLIED`, `REVIEW`, `INTERVIEW`, `OFFER`, `HIRED`, `REJECTED`. Allowed transitions are `APPLIED→REVIEW|REJECTED`, `REVIEW→INTERVIEW|REJECTED`, `INTERVIEW→OFFER|REJECTED`, `OFFER→HIRED|REJECTED`. `HIRED` and `REJECTED` are terminal.

Roles:

| Role | Create job / apply | Early pipeline | Offer / hire | Audit / retention |
| --- | --- | --- | --- | --- |
| Recruiter | Yes | Yes | No | No |
| Hiring manager | No | No | Yes | No |
| Tenant admin | Yes | Yes | Yes | Yes |

Tenant membership comes from the authenticated principal and the `memberships` table. A client `X-Tenant-Id` header is ignored. A foreign application returns `404`.

Seeded tenants: `tenant-north`, `tenant-south`. Seeded candidates are codes such as `cand-north-01`. Users: `recruiter-north`, `manager-north`, `admin-north`, and the south equivalents.

The schema is shared. Every job, candidate, application, and history row carries `tenant_id` in keys, foreign keys, and indexes. Composite foreign keys reject a south application that points at a north job. Application queries always filter by the membership tenant. PostgreSQL row-level security was not chosen; see [docs/adr-0001-shared-schema-tenancy.md](docs/adr-0001-shared-schema-tenancy.md).

Each tenant has a quota of 20 applications. The tenant row is locked before the count. A stale `If-Match` returns `412`. A duplicate candidate+job application returns `409`. History is written in the same transaction as the status change.

Status changes write an outbox row in the same transaction. Delivery is at-least-once on topic `recruitment.events`. The inbox deduplicates by event ID. Events carry tenant id, application id, and status. They do not carry candidate codes.

Retention deletes `REJECTED` applications older than 30 days for the admin's tenant, after writing an audit row. Audit rows are immutable. See [docs/retention-policy.md](docs/retention-policy.md) and [docs/threat-model.md](docs/threat-model.md).

## Startup

Java 21, Docker, and the repository Maven Wrapper.

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
cd case-studies/multi-tenant-recruitment
export POSTGRES_HOST_PORT=5443
export KAFKA_HOST_PORT=9092
docker compose up -d
export POSTGRES_PORT=5443
export POSTGRES_PASSWORD=recruitment-local-only
export RECRUIT_RECRUITER_NORTH_PASSWORD=replace-local-recruiter-north
export RECRUIT_MANAGER_NORTH_PASSWORD=replace-local-manager-north
export RECRUIT_ADMIN_NORTH_PASSWORD=replace-local-admin-north
export RECRUIT_RECRUITER_SOUTH_PASSWORD=replace-local-recruiter-south
export RECRUIT_MANAGER_SOUTH_PASSWORD=replace-local-manager-south
export RECRUIT_ADMIN_SOUTH_PASSWORD=replace-local-admin-south
../../mvnw -f pom.xml -B spring-boot:run
```

The process binds to `127.0.0.1:8093`. It refuses to start if a synthetic password is blank. Host port 5432 was already in use on the verification machine, so the smoke used 5443.

Health: `GET /actuator/health`. Readiness checks the database.

OpenAPI: `GET /v3/api-docs`.

## Synthetic examples

```bash
curl -sS -u recruiter-north:replace-local-recruiter-north \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-job-1' \
  -d '{"title":"synthetic-backend"}' \
  http://127.0.0.1:8093/api/v1/jobs

curl -sS -u recruiter-north:replace-local-recruiter-north \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: smoke-apply-1' \
  -d '{"candidateCode":"cand-north-01"}' \
  http://127.0.0.1:8093/api/v1/jobs/{jobId}/applications

curl -sS -u recruiter-north:replace-local-recruiter-north \
  -H 'Content-Type: application/json' \
  -H 'If-Match: 1' \
  -X PATCH \
  -d '{"status":"REVIEW"}' \
  http://127.0.0.1:8093/api/v1/applications/{applicationId}/status
```

A south recruiter listing applications must not see the north rows:

```bash
curl -sS -u recruiter-south:replace-local-recruiter-south \
  -H 'X-Tenant-Id: tenant-north' \
  http://127.0.0.1:8093/api/v1/applications
```

## Failure drill

Pause Kafka after Compose is healthy. Create still commits the job and an outbox row. After unpause, the relay catches up. See [docs/failure-drill.md](docs/failure-drill.md).

## Tests

```bash
./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B verify
./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B verify -Pintegration
```

Integration tests start real PostgreSQL 18.7 and Kafka 4.4.0 containers. They do not mock the database or the broker.

## Assumptions, SLO, and limits

These figures are hypothetical study assumptions, not measurements:

- 10 application writes per second at peak
- write p99 under 200 ms on one local process
- one PostgreSQL, one Kafka broker, one application process
- two synthetic tenants, quota 20 applications each

Limits:

- Synthetic candidate codes only. No names, emails, phones, or protected traits.
- No ranking, scoring, or automated selection.
- Shared schema with application-enforced tenant filters. RLS is documented, not enabled.
- Java 25 module check NOT RUN. External CI NOT RUN. Dockerfile image build NOT RUN.

## Diagrams

```mermaid
flowchart LR
  Recruiter -->|HTTP basic| API[Recruitment API]
  Manager -->|HTTP basic| API
  Admin -->|HTTP basic| API
  API --> PG[(PostgreSQL shared schema)]
  API --> Outbox[Outbox]
  Outbox --> Kafka[Kafka recruitment.events]
  Kafka --> Inbox[Inbox notifications]
```

```mermaid
sequenceDiagram
  participant Recruiter
  participant API
  participant PG as PostgreSQL
  Recruiter->>API: POST /api/v1/jobs/{id}/applications
  API->>PG: membership tenant, quota lock, insert application and history
  API->>PG: audit and outbox in the same transaction
  API-->>Recruiter: 201 APPLIED version 1
```

```mermaid
sequenceDiagram
  participant South
  participant API
  participant PG as PostgreSQL
  South->>API: PATCH north application with If-Match
  API->>PG: lookup by membership tenant and id
  PG-->>API: no row
  API-->>South: 404
```
