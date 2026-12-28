# Evidence — repository bootstrap

- Date: 2026-12-28
- Operator: local bootstrap task
- Git revision: none (directory is not a git repository)
- Scope: root repository bootstrap

## Environment

- OS: macOS Darwin 25.6.0, arm64
- Java baseline used for Maven: Homebrew OpenJDK `21.0.4` (`/opt/homebrew/opt/openjdk@21`)
- Default `java` on PATH before setting `JAVA_HOME`: Oracle `25.0.2`
- Maven Wrapper: `3.4.0`, distribution Apache Maven `3.10.3`
- Docker: `24.0.2`, daemon running; Compose `v2.19.1`
- Python: `3.12.6` available at `/opt/homebrew/bin/python3.12`; default `python3` is `3.11.4`

## Commands

| Command | Exit code | Result |
| --- | --- | --- |
| `java -version` with `JAVA_HOME` set to Homebrew JDK 21 | 0 | PASS — OpenJDK 21.0.4 |
| `./mvnw -version` | 0 | PASS — Maven 3.10.3 on Java 21.0.4 |
| `./mvnw -B verify` on Java 21 | 0 | PASS — root POM enforcer |
| `./mvnw -B verify` on Java 25.0.2 | 1 | PASS for the contract — default enforcer rejected `[21,22)` |
| `./mvnw -B -Pjava25-compat verify` on Java 25.0.2 | 0 | PASS — root POM only |
| `./mvnw -B dependency:get -Dartifact=org.springframework.boot:spring-boot-dependencies:4.2.1:pom` | 0 | PASS — artifact exists |
| `./mvnw -B dependency:get -Dartifact=org.junit.jupiter:junit-jupiter:6.1.3` | 0 | PASS — artifact exists |
| `./mvnw -B dependency:get -Dartifact=org.testcontainers:testcontainers:2.0.5` | 0 | PASS — artifact exists |
| `./mvnw -B dependency:get -Dartifact=org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.1` | 0 | PASS — artifact exists |
| Ruby YAML parse of workflow, Dependabot, allowlist, and issue templates | 0 | PASS |
| `python3 .github/scripts/read-ci-modules.py` for unit, java25, integration | 0 | PASS — all allowlists empty |
| Application module `./mvnw -f <module>/pom.xml -B verify` | — | NOT RUN — no module exists |
| Application `./mvnw -f <module>/pom.xml -B -Pintegration verify` | — | NOT RUN — no module exists |
| External GitHub Actions | — | NOT RUN — workflows were validated locally only |

## Test summary

- Unit / slice: root aggregator only. No application tests exist.
- Integration: NOT RUN
- Negative: default Java 25 build failed enforcer as intended
- Concurrent: NOT RUN
- Retry: NOT RUN
- Isolation: NOT RUN

Exact Surefire/Failsafe totals: none. The root project has packaging `pom` and no child modules.

## Coverage

- Domain line coverage: NOT RUN — no domain code
- Module line coverage: NOT RUN
- Aggregate coverage: NOT RUN
- Branch coverage: NOT RUN
- Notes: JaCoCo 0.8.16 and the 80% domain line rule are configured in plugin management for future modules. No exclusions were added.

## Status

- Overall bootstrap: PASS for local root verification
- Application modules: planned, NOT RUN
- CI allowlist: empty on purpose
- Blockers:
  - Source-code license is pending owner confirmation
  - Local JDK 21 is Homebrew `21.0.4`, older than Temurin `21.0.13.1`
  - `/usr/libexec/java_home -v 21` returned JDK 25 on this machine
  - Book chapter numbers and Amazon URL remain `UNRESOLVED`
  - Directory is not a git repository; no commit was created
- Local-only limitations: no remote, no published CI, no running services
- Reproducible commands:

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
java -version
./mvnw -version
./mvnw -B verify
```
