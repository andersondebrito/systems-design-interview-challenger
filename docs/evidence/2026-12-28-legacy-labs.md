# Evidence — legacy labs L01–L14

- Date: 2026-12-28
- Operator: local import task
- Git revision: not recorded; no commit was created for this import
- Scope: `labs/legacy` local models only

The historical log remains `labs/legacy/test-results.txt`. This file is the new run.

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java 21 command runtime: Homebrew OpenJDK `21.0.4` (`2024-07-16`)
- Java 25 extra runtime: Oracle `25.0.2` (`2026-01-20`)
- Python used by the script: `3.12.6` through a temporary `python3` shim
- Default `python3` on PATH before the shim: `3.11.4`
- SQLite reported by `sqlite3.sqlite_version`: `3.51.2`
- Docker: present, not used
- Spring recipe: NOT RUN

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `bash labs/legacy/run-tests.sh` with Java 21.0.4 and Python 3.12.6 | 0 | PASS |
| `bash labs/legacy/run-tests.sh` with Java 25.0.2 and Python 3.12.6 | 0 | PASS, compatibility only |
| `mvn -f labs/legacy/examples/spring-recipe/pom.xml verify` | — | NOT RUN |
| `docker compose` for the quarantined recipe | — | NOT RUN |
| External GitHub Actions `Legacy labs` workflow | — | NOT RUN |

## Test summary

Java 21 run:

- Java: `Java tests passed: 17` (17 `PASS` lines)
- SQLite: `Ran 8 tests` and `OK`
- Python retrieval/policy: `Ran 6 tests` and `OK`
- Negative, concurrent, replay, and rollback cases are inside those counts. They are not a separate suite.
- Elapsed SQLite time printed by unittest: `0.215s`
- Elapsed Python retrieval/policy time printed by unittest: `0.000s`

Java 25 compatibility run printed the same 17 / 8 / 6 counts and `OK`. SQLite elapsed time on that run was `0.118s`.

## Comparison with `labs/legacy/test-results.txt`

| Item | Historical log | This run | Difference |
| --- | --- | --- | --- |
| Java tests | 17 | 17 | Same count |
| SQLite tests | 8, `OK` | 8, `OK` | Same count |
| Python tests | 6, `OK` | 6, `OK` | Same count |
| JDK | OpenJDK `21.0.13.1` Debian, `2026-11-17` | Homebrew OpenJDK `21.0.4`, `2024-07-16` | Older local JDK patch. No assertion failed |
| Python | `3.12.16` | `3.12.6` | Older local Python patch. No assertion failed |
| SQLite | `3.55.0` | `3.51.2` | Older local SQLite library. No assertion failed |
| SQLite elapsed | `0.040s` | `0.215s` on Java 21 | Timing only |
| Java 25 | not in the historical log | local compatibility run passed the same counts | Not part of the historical 31 |

The PASS lines and unittest names match the historical log. This is a local execution result. It is not a GitHub Actions result.

## Coverage

- JaCoCo domain coverage: NOT RUN. These files are single-file labs, not a Maven module.

## Status

- Overall local models: PASS
- Spring recipe and its tests: NOT RUN
- External CI: NOT RUN
- Blockers: none for the local script. The Spring recipe stays quarantined.
- Local-only limitations: JDK, Python, and SQLite patches differ from the historical log; the script needs `python3` to be 3.12 or newer.
- Reproducible command:

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
shim="$(mktemp -d)"
ln -s "$(command -v python3.12)" "$shim/python3"
export PATH="$JAVA_HOME/bin:$shim:$PATH"
bash labs/legacy/run-tests.sh
rm -rf "$shim"
```
