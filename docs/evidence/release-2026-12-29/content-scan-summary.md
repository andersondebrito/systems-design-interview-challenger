# Content scan summary — 2026-12-29

This is a local heuristic scan. It is not legal clearance and not a dedicated secret-scanner pass. `gitleaks`, `trivy`, and `osv-scanner` were absent.

## Scope

- Working tree, excluding `.git`, `target`, and `.idea`
- Tracked git history filename search
- `git log -S` for private keys, AWS-style keys, GitHub PATs, Stripe live keys, `amazon.com`, and ISBN
- Listing of gitignored `.local-input/` and `.local-prompts/`

## Findings

| Check | Result |
| --- | --- |
| Tracked manuscript, Kindle, EPUB, MOBI, PDF, cover image | None found |
| Historical filenames matching manuscript/cover/ISBN | None found |
| History search for private keys, `AKIA`, `ghp_`, `sk_live_`, `amazon.com`, ISBN | No commits |
| Dedicated secret scanner | NOT RUN, tools absent |
| Amazon product URL | Placeholder `UNRESOLVED` only |
| Synthetic emails | `*.example.test` in notification fixtures |
| Card-like regex hits | False positives: UUIDs, timestamps, Maven metadata numbers |
| Workflows | `contents: read` only. No deploy workflow. No `secrets.` references |
| Gitignored `.local-input/Systems_Design_Interview_Challenger_Labs.zip` | Present locally. Listing shows lab source already imported under `labs/legacy/`. Not tracked. Do not publish this zip without owner review |
| `.local-prompts/` | Empty except `.gitkeep` |

## Concerns requiring owner review

1. The owner later confirmed the Apache License 2.0 for original source code only. The book and cover stay outside that license.
2. The ignored labs zip must stay out of any public tree.
3. A scan cannot prove the absence of unpublished book text. The owner should still review the public diff.
4. Case-study modules still return HTTP 500 on some database-down paths. That is an operational defect, not a secret leak.

Do not rewrite history or delete user files from this scan alone.
