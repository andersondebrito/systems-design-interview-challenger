# Manual release checklist

Owner checklist for a first public portfolio release. This file does not publish anything.

Suggested version if gates later pass: `v0.1.0`. Current Maven version: `0.1.0-SNAPSHOT`.

Do not tag, push, or create a GitHub release until every blocked gate below is accepted or fixed.

## Before making the repository public

- [x] Confirm the source-code license and add `LICENSE` for source only. See [../license-decision.md](../license-decision.md). Apache License 2.0 was confirmed on 2026-12-29.
- [ ] Keep book text, cover art, and manuscript files out of the public tree.
- [ ] Review git history for secrets, personal data, employer material, and unpublished book content. A local scan is not clearance.
- [ ] Confirm `.local-input/` and `.local-prompts/` stay gitignored. Do not publish `Systems_Design_Interview_Challenger_Labs.zip`.
- [ ] Replace Amazon `UNRESOLVED` only with owner-supplied URLs.
- [ ] Display a cover only if approved art and public-use permission exist.
- [ ] Decide public repository visibility.
- [ ] Protect `main` with pull requests and required passing checks.
- [ ] Confirm GitHub Actions has no deploy workflow and no default secrets. Current workflows request `contents: read` only.
- [ ] Run external CI after the owner authorizes a remote run. Local PASS is not CI PASS.
- [ ] Install and run a secret scanner and a dependency scanner, or explicitly accept NOT RUN.
- [ ] Decide whether HTTP 500 on database-down case-study paths must be fixed before release.
- [ ] Tag `v0.1.0` only after the owner approves.
- [ ] Publish release notes from [CHANGELOG.md](../../CHANGELOG.md) and [pr-description.md](pr-description.md).

## Known failing or unrun gates on 2026-12-29

| Gate | Status |
| --- | --- |
| Source-code license | Apache License 2.0, source code only |
| Amazon URL | pending `UNRESOLVED` |
| External CI | NOT RUN |
| Secret and dependency scanners | NOT RUN |
| Docker image builds | NOT RUN |
| Kubernetes deploy | NOT RUN; kubectl dry-run FAIL |
| Measured benchmarks | NOT RUN |
| Case-study DB-down HTTP mapping | FAIL on URL create, reservation slots, ingestion accept |
| Remaining unnamed case studies | planned |
