# Microservices

Study index for chapters 8–13, 31–36. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Service boundaries and isolation. A process split is justified only by an independent failure or scaling need. This folder does not contain services.

## Prerequisite

Distributed systems and Spring Boot.

## Concept checklist

- Draw the trust boundary and the data owner.
- Give each dependency a timeout, a bulkhead, and a retry budget.
- Propagate a correlation ID. Do not put secrets or personal data in logs.
- Authorize at the resource, not only at the edge.
- Keep one deployable unit until the split pays for its operational cost.

## Labs and projects

- Labs: L08 bulkhead in [labs/legacy/Labs.java](../labs/legacy/Labs.java).
- Projects: The notification platform keeps fake providers in process and uses a timeout plus a retry budget: [case-studies/notification-platform](../case-studies/notification-platform/README.md). The distributed job scheduler bounds the worker pool and rejects untrusted job types: [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.md). Ride dispatch bounds nearby search with a semaphore bulkhead: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md). L08 remains an educational bulkhead model.

## Independent exercise

Search and checkout share one thread pool of 20. Search latency jumps to 2 seconds and checkout starts timing out. Propose a bulkhead split, the rejection behavior when the checkout pool is full, and the metric that shows the pools are isolated.

## Trade-off or error scenario

A shared pool is simpler and lets one slow dependency exhaust every caller. A bulkhead wastes some idle capacity and contains the failure.

## Sources

- [W3C Trace Context](https://www.w3.org/TR/trace-context/) — verified 2026-12-28.
- [OpenTelemetry trace API](https://opentelemetry.io/docs/specs/otel/trace/api/) — verified 2026-12-28.

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
