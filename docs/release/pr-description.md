# Pull request description — release candidate documentation

Use this text only if the owner later asks to open a pull request. Do not open it from this increment.

## Summary

- Align root README tables, study status words, and portfolio pages with the 18 implemented modules and the 2026-12-29 verification matrix.
- Record the Apache License 2.0 for source code, third-party notices, content-scan concerns, and a manual release checklist. The book and cover stay outside that license.
- Keep Amazon URLs as `UNRESOLVED`. Do not add cover art, badges, or fabricated product facts.
- Suggested version `v0.1.0` remains blocked. This change does not tag, publish, or deploy.

## Test plan

- [ ] `./mvnw -B verify` on Java 21
- [ ] `bash labs/legacy/run-tests.sh`
- [ ] Relative Markdown link check
- [ ] Confirm `.github/workflows/` still has no deploy job and no `secrets.` references
- [ ] Owner review of license, history, and Amazon placeholders

## Out of scope

- Mapping case-study database outages to HTTP 503
- Public visibility, tags, and GitHub releases
- Scanner installation, image builds, Kubernetes deploy, and measured benchmarks
