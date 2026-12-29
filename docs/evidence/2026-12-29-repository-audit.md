# Evidence — repository-wide audit

- Date: 2026-12-29
- Operator: local agent run
- Git revision: `e2efbe3`
- Scope: root reactor, 18 registered modules, legacy labs, selected smokes, static operational review

## Environment

- OS: macOS 26.6.2, arm64
- Java 21: Homebrew OpenJDK 21.0.4
- Java 25: Oracle 25.0.2
- Maven: 3.10.3
- Docker: 24.0.2
- Python: 3.11.4 for `labs/legacy/run-tests.sh`

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| Per-module `./mvnw -f <module>/pom.xml -B verify` | 0 | PASS, all 18 modules |
| Per-module `./mvnw -f <module>/pom.xml -B verify -Pintegration` | 0 | PASS, all 18 modules |
| `./mvnw -B verify` | 0 | PASS, finished 2026-12-29T21:11:01Z |
| `bash labs/legacy/run-tests.sh` | 0 | PASS, 17/8/6 |
| Per-module `./mvnw -f <module>/pom.xml -B -Pjava25-compat verify` | 0 | PASS, all 18 modules, unit only |
| `./mvnw -B -Pjava25-compat verify` | 0 | PASS, finished 2026-12-29T21:17:55Z |
| Selected Compose smokes | 0 | URL, rate limiter, reservations, ingestion PASS with recorded 500s on DB-down writes/reads |
| `kustomize build kubernetes/url-shortener/overlays/local` | 0 | PASS, static |
| `kubectl apply --dry-run=client` | 1 | FAIL, API refused |
| Dependency/secret scanners |  | NOT RUN, tools absent |
| Benchmarks |  | NOT RUN, owner approval absent |
| Image builds |  | NOT RUN |
| Kubernetes deploy |  | NOT RUN |
| External CI |  | NOT RUN |

Exact module counts are in [verification-matrix.md](verification-matrix.md).

## Status

- Overall: not all complete
- Blockers: scanners absent; Kubernetes API down; benchmark approval absent
- Local-only limitations: educational laptop run, disk 93% full, unrelated containers preserved
