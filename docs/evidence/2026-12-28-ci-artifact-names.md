# Evidence — GitHub Actions artifact names

- Date: 2026-12-28
- Operator: local agent run
- Git revision: working tree on `6c68015`, not committed
- Scope: `.github/workflows/unit.yml`, `.github/workflows/integration.yml`, `.github/scripts/sanitize-artifact-name.py`

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Python: 3.11.4
- actionlint: 1.7.12, installed locally with Homebrew for this check
- GitHub Actions: NOT RUN

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| Local sanitizer cases, including the three required slash replacements and `$GITHUB_OUTPUT` writes | 0 | PASS, 6 cases |
| Uniqueness check for current unit and integration allowlists plus `root-unit-logs` | 0 | PASS, 17 names, 17 unique, 0 invalid characters |
| `actionlint .github/workflows/*.yml` | 0 | PASS, no findings |
| External GitHub Actions unit or integration workflow |  | NOT RUN |

## Required sanitizer cases

- `integration-case-studies/distributed-rate-limiter` → `integration-case-studies-distributed-rate-limiter`
- `integration-case-studies/url-shortener` → `integration-case-studies-url-shortener`
- `integration-artificial-intelligence/rag` → `integration-artificial-intelligence-rag`

Workflow uploads append `-java21` after the module path so a later Java-version matrix in the same workflow stays unique.

## Status

- Overall: PASS for local sanitizer checks and actionlint
- Blockers: none for those local commands
- Local-only limitations: GitHub-hosted artifact upload was not executed. External CI remains NOT RUN.
- Reproducible commands: the sanitizer cases above, then `actionlint .github/workflows/*.yml`
