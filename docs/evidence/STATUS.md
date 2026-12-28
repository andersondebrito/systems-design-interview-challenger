# Evidence and status conventions

Use these words the same way in READMEs, roadmaps, and evidence files.

| Status | Use it when |
| --- | --- |
| planned | The work is described and the directory or module does not exist, or exists only as an index |
| implemented | Source that can be run is in the repository |
| PASS | You ran a command and it exited successfully. Record the command and the date |
| FAIL | You ran a command and it failed. Keep the error |
| NOT RUN | You did not run it. Name the blocker |

## Rules

- A test file, workflow, or diagram is not a pass.
- Historical logs stay distinct from new evidence. `labs/legacy/test-results.txt` is historical. `docs/evidence/` holds new runs.
- Do not copy lab source into theme folders. Link the canonical file.
- Do not link a directory that does not exist. Write `planned: folder/name` as plain text.
- Version-dependent claims cite a fetched official page and the date. If a fetch failed, mark the URL unverified.
- Load-test tables stay empty until a run. Do not invent latency, throughput, or cost.
- Chapter ranges in the roadmap are a study correlation. They are not a copy of the book.

## Recorded evidence

The index of runs is [README.md](README.md).
