# Fundamentals

Study index for chapters 1–7. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Requirements, API shape, and capacity estimates. This folder is a study index. Runnable code stays in the labs and, later, in a canonical module.

## Prerequisite

None. Start here.

## Concept checklist

- Separate functional requirements from latency, availability, and consistency targets.
- Write an API contract with versioning, validation, and error shape before choosing storage.
- Estimate capacity with units: requests per second, payload bytes, retention days, and peak factor.
- Apply Little's law as L = λW, keeping λ in requests/second and W in seconds so L is a count of in-flight requests.
- State hypothetical SLO and cost assumptions as hypothetical. Do not invent measured throughput.

## Labs and projects

- Labs: L01 booking and HTTP replay in [labs/legacy/Labs.java](../labs/legacy/Labs.java). Catalog: [labs/README.md](../labs/README.md).
- Projects: Appointment reservations implement hold, confirm, and cancel: [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.md). Private messaging states a versioned API, membership errors, and hypothetical SLO assumptions: [case-studies/private-messaging](../case-studies/private-messaging/README.md). Video delivery states hypothetical upload and playback assumptions: [case-studies/video-delivery](../case-studies/video-delivery/README.md). E-commerce checkout states hypothetical create and saga assumptions: [case-studies/ecommerce-checkout](../case-studies/ecommerce-checkout/README.md). Payment orchestration states hypothetical authorize and reconcile assumptions: [case-studies/payment-orchestration](../case-studies/payment-orchestration/README.md). The financial ledger states hypothetical post and reconcile assumptions: [case-studies/financial-ledger](../case-studies/financial-ledger/README.md). Multi-tenant recruitment states hypothetical write assumptions: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md). Ride dispatch states hypothetical location and offer assumptions: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md). Event ingestion analytics states hypothetical accept and aggregation assumptions: [case-studies/event-ingestion-analytics](../case-studies/event-ingestion-analytics/README.md). The quarantined recipe under `labs/legacy/examples/spring-recipe/` is not this project. L01 remains an educational model.

## Independent exercise

A help desk receives 40 ticket creates per second at peak. Mean time in the service is 250 ms. Compute in-flight requests with Little's law, show the unit cancellation, then recompute if the mean rises to 2 seconds because a dependency slows down. Write the admission-control decision you would make before the queue grows without bound.

## Trade-off or error scenario

A short timeout protects the caller and can create duplicate work if the client retries a request that already succeeded. Pair the timeout with an idempotency key scoped to the caller, as L01 does in process.

## Sources

- [RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457.html) — verified 2026-12-28.
- Little's law primary ACM page `https://dl.acm.org/doi/10.1145/1435417.1435432` returned HTTP 403 on 2026-12-28. The formula above is the standard statement L = λW; the ACM page is marked unverified.

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
