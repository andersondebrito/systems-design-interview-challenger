# Contributing

Read [AGENTS.md](AGENTS.md) and the root [README.md](README.md) before changing this repository.

## Scope

- One prompt or coherent increment per pull request.
- Preserve unrelated local edits.
- Do not push, deploy, or publish unless the owner asks.
- Do not add a Maven module until it builds independently.

## Local checks

```bash
export JAVA_HOME=... # JDK 21
./mvnw -B verify
```

When a module exists:

```bash
./mvnw -f <module>/pom.xml -B verify
./mvnw -f <module>/pom.xml -B -Pintegration verify
```

Record actual results in `docs/evidence/` or the module docs. Use PASS, FAIL, or NOT RUN. Do not invent test output.

## Pull requests

Use the pull request template. Include:

- what changed and why
- commands run
- evidence and status
- limitations
- confirmation that book content, secrets, and real data were not added

## Licensing

Source-code licensing is pending. See [LICENSE-PENDING.md](LICENSE-PENDING.md). Do not add a license file unless the owner confirms the choice.
