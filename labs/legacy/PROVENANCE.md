# Provenance

Original companion labs copied without source edits on 2026-12-28.

| Item | Value |
| --- | --- |
| Source path | `/Users/andersonoliveira/Documents/Systems_Design_Interview_Challenger/Systems_Design_Interview_Challenger_Labs` |
| Preserved archive | `.local-input/Systems_Design_Interview_Challenger_Labs.zip` |
| Archive SHA-256 | `387f0be42eb4090e003cf39720590354ccde93d7b0723d8f36df3a3b7d13e070` |
| Owner line in the original README | Anderson de Brito Oliveira |
| Symlinks | none |
| Unexpected executables | none. The only executable bit is `run-tests.sh` |

`.local-input/` is gitignored. The archive stays outside Git.

## Review before enabling tests

- No private keys, cloud credentials, employer hosts, or internal URLs.
- `Labs.java` opens an HTTP server on the loopback address and an ephemeral port, then stops it in the same test.
- `sql_labs.py` uses a temporary SQLite file. `ai_labs.py` is in-process only.
- `run-tests.sh` changes to its own directory and runs `java` and `python3`. It does not download code or start Docker.
- The historical log is `test-results.txt`. A new run is recorded separately under `docs/evidence/`.

## Copied files

Companion code at `labs/legacy/`: `Labs.java`, `sql_labs.py`, `ai_labs.py`, `run-tests.sh`, original `README.md`, historical `test-results.txt`.

The original workflow file is preserved at `examples/original-workflow/test.yml`. It is not the active root workflow.

The Spring recipe is preserved byte-for-byte under `examples/spring-recipe/` and is quarantined. See `examples/spring-recipe/QUARANTINE.md`.
