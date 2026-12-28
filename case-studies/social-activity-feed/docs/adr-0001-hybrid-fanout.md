# ADR 0001 — Hybrid fan-out, read-time authorization, and optional first-page cache

- Status: accepted for the local study module
- Date: 2026-12-28

## Context

A chronological feed can fan every post out to every follower, or assemble the feed at read time. Celebrity authors make write fan-out expensive. Caches can leak a post after unfollow, delete, or block if the read path trusts the cached payload.

## Decision

- Authors below the follower threshold use fan-out-on-write into `feed_inbox` in bounded batches.
- Authors at or above the threshold use fan-out-on-read. The reader pulls those posts and merges them with the inbox.
- Merge deduplicates by post id and orders by `createdAt DESC, id DESC`. The cursor encodes that pair.
- Every feed read re-checks follow, block, delete, and visibility. The cursor is a position, not a claim.
- Redis stores only the first page and only when `feed_version` matches. Redis failure falls back to PostgreSQL.
- Kafka events are keyed by author. The consumer inbox unique `event_id` makes replay a no-op.

## Consequences

- Create returns before followers see the post.
- A celebrity post can appear without inbox rows.
- Cache TTL and version bumps bound staleness. Authorization still runs on a hit.
- Inbox rebuild is a documented operational step.

## Alternatives

| Option | Why it was not chosen |
| --- | --- |
| Fan-out-on-write for every author | A high-follower author writes one inbox row per follower on every post |
| Fan-out-on-read for every author | A reader with many ordinary follows scans every followed author on every request |
| Trust the cached page | Unfollow, delete, or block could leak a restricted post |

## Evidence

See [docs/evidence/2026-12-28-social-activity-feed.md](../../../docs/evidence/2026-12-28-social-activity-feed.md).
