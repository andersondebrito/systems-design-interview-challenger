# Distributed systems

Study index for chapters 8–13. Status: **planned** as a canonical module. Existing runnable code is linked below and is not copied into this folder.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Replication, partitions, leases, and failure. Local models live in the legacy labs. No distributed cluster is implemented in this folder.

## Prerequisite

Fundamentals, chapters 1–7.

## Concept checklist

- State the failure model: crash, timeout, or partition.
- Distinguish CAP during a partition from PACELC latency versus consistency when the system is healthy.
- Write quorum assumptions: replica count, read quorum, write quorum, and what happens to a minority.
- Use a fencing token so an expired owner cannot write after takeover.
- Bound retries with a budget, backoff, and a terminal failure. A timeout is not proof that the remote side did nothing.

## Labs and projects

- Labs: L04 quota, L05 fenced lease, and L08 bulkhead in [labs/legacy/Labs.java](../labs/legacy/Labs.java). L05 remains an educational lease model and does not prove hold expiry in the reservations service or sink fencing in the job scheduler.
- Projects: The distributed rate limiter is the canonical case for a shared admission decision: [case-studies/distributed-rate-limiter](../case-studies/distributed-rate-limiter/README.md). Appointment reservations expire holds from an injected clock: [case-studies/appointment-reservations](../case-studies/appointment-reservations/README.md). The distributed job scheduler claims due runs in PostgreSQL and checks fencing in the effect sink: [case-studies/distributed-job-scheduler](../case-studies/distributed-job-scheduler/README.md). The social activity feed documents eventual consistency between post accept and follower visibility: [case-studies/social-activity-feed](../case-studies/social-activity-feed/README.md). Multi-tenant recruitment stores a per-tenant application quota: [case-studies/multi-tenant-recruitment](../case-studies/multi-tenant-recruitment/README.md). Ride dispatch fences offers with a generation token: [case-studies/ride-dispatch](../case-studies/ride-dispatch/README.md). L04 remains an educational quota model, not those services. L05 remains an educational lease model, not the dispatch offer fence.

## Independent exercise

Three replicas store a seat map. You require W=2 and R=2. A partition leaves one replica alone. Say which side may accept a write, which side must refuse, and why a client timeout on the majority side still needs an idempotent retry.

## Trade-off or error scenario

CAP asks what you give up when a partition happens. PACELC adds the healthy-path choice: lower latency or stronger consistency. A system can be available and consistent inside one datacenter and still choose latency over consistency across regions.

## Sources

- [Gilbert and Lynch, Perspectives on the CAP Theorem](https://groups.csail.mit.edu/tds/papers/Gilbert/Brewer2.pdf) — verified 2026-12-28.
- [Brewer, PODC 2000 keynote](https://www.cs.berkeley.edu/~brewer/cs262b-2004/PODC-keynote.pdf) — verified 2026-12-28 after redirect.
- [Abadi, PACELC note](https://dbmsmusings.blogspot.com/2010/04/problems-with-cap-and-yahoos-little.html) — verified 2026-12-28.

Roadmap: [docs/study-roadmap/](../docs/study-roadmap/README.md)
