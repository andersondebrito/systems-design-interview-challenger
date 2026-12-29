# ADR 0001 — Toolchain pins

- Status: accepted for bootstrap
- Date: 2026-12-28
- Deciders: repository bootstrap task

## Context

The companion needs a supported Java 21 baseline, a reproducible Maven build, and Spring Boot dependency management. Versions must be real, patched, and documented from official sources. No application module exists yet, so this ADR pins the toolchain only.

## Decision

| Item | Pin | Why |
| --- | --- | --- |
| Java baseline | 21 | Contract requirement. Spring Boot 4.2 supports Java 17 through 27, so 21 is in range. |
| Optional compatibility JDK | 25 | Separate CI workflow and Maven profile `java25-compat`. Default enforcer still requires `[21,22)`. |
| Maven | 3.10.3 | Current recommended Maven 3 line on 2026-12-28. Maven 4.0.0-rc-7 is a preview and is not used. |
| Maven Wrapper | 3.4.0, type `bin` | Current wrapper release. Checksums locked in `.mvn/wrapper/maven-wrapper.properties`. |
| Spring Boot | 4.2.1 | Current supported patched line. Released 2026-12-18. OSS support listed through 2027-12-31. |
| JUnit Jupiter | 6.1.3 | Managed by Spring Boot 4.2.1. |
| Mockito | 5.24.0 | Managed by Spring Boot 4.2.1. |
| Testcontainers | 2.0.5 | Managed by Spring Boot 4.2.1. Artifact IDs use the 2.x names such as `testcontainers-junit-jupiter`. |
| JaCoCo | 0.8.16 | Current Maven Central release. Domain line coverage minimum 80%. |
| maven-compiler-plugin | 3.16.0 | Managed by Spring Boot 4.2.1. |
| maven-surefire-plugin / maven-failsafe-plugin | 3.6.1 | Managed by Spring Boot 4.2.1. |
| maven-enforcer-plugin | 3.8.0 | Current Maven Central release. Boot 4.2.1 still manages 3.6.3, which failed locally on the removed `requireEncoding` rule. |
| springdoc-openapi | 3.3.1 | Current 3.x line for Spring Boot 4.2. Not managed by the Boot BOM. |
| Runtime image | `eclipse-temurin:21.0.13.1_2-jre-noble` | Current Temurin 21 JRE tag observed on Docker Hub. |
| PostgreSQL image | `postgres:18.7` | Current 18.x patch tag observed on Docker Hub. |
| pgvector image | `pgvector/pgvector:1.0.0-pg18` | Official pgvector image with PostgreSQL 18.7 and extension `vector` 1.0.0, verified locally on 2026-12-29. |
| Redis image | `redis:8.10.5` | Current 8.x patch tag observed on Docker Hub. |
| Kafka image | `apache/kafka:4.4.0` | Matches the Kafka client version managed by Spring Boot 4.2.1. |
| OpenSearch image | `opensearchproject/opensearch:3.10.1` | Current 3.10 patch tag observed on Docker Hub. |

`latest` is not used.

## Sources checked on 2026-12-28

- Spring Boot project page: https://spring.io/projects/spring-boot — listed 4.2.1
- Spring Boot 4.2.1 system requirements: https://docs.spring.io/spring-boot/4.2.1/system-requirements.html
- Spring Boot 4.2.1 release: https://github.com/spring-projects/spring-boot/releases/tag/v4.2.1 — published 2026-12-18
- Spring Boot support table: https://endoflife.date/spring-boot
- Maven Central `spring-boot-dependencies` metadata: https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-dependencies/maven-metadata.xml
- Maven Central BOM POM: https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.1/spring-boot-dependencies-4.2.1.pom
- Apache Maven download page: https://maven.apache.org/download.cgi — current Maven 3.10.3
- Maven Wrapper docs: https://maven.apache.org/tools/wrapper/
- Maven Wrapper 3.4.0 release: https://github.com/apache/maven-wrapper/releases — 2026-12-25
- JaCoCo plugin metadata: https://repo1.maven.org/maven2/org/jacoco/jacoco-maven-plugin/maven-metadata.xml
- Testcontainers 2.0.5 docs: https://java.testcontainers.org/
- springdoc compatibility: https://springdoc.org/
- Temurin support table: https://endoflife.date/eclipse-temurin — 21.0.13.1+2 listed as latest 21 on that page
- Docker Hub tag APIs for `eclipse-temurin`, `postgres`, `redis`, `apache/kafka`, and `opensearchproject/opensearch`

## Local verification notes

On the bootstrap machine:

- Default `java` was Oracle 25.0.2. The baseline build must set `JAVA_HOME` to JDK 21.
- Homebrew OpenJDK 21.0.4 was used for local verification. That patch is older than Temurin 21.0.13.1. Upgrade the local JDK before treating this machine as a fully patched 21 runtime.
- `./mvnw -B verify` succeeded on Java 21.0.4 with Maven 3.10.3.
- The same command on Java 25.0.2 failed the default enforcer, as intended.
- `./mvnw -B -Pjava25-compat verify` succeeded on Java 25.0.2 for the root POM only.

## Consequences

- Future modules import Boot 4.2.1 and inherit plugin management from the root POM.
- Modules stay unregistered until they build.
- Container pins will be copied into per-app Compose files when those apps exist. There is no global Compose file.
- Revisit this ADR when Spring Boot 4.2 leaves OSS support or when a newer patched 4.2.x is required.

## Alternatives considered

- Spring Boot 3.5.16: OSS support ended 2026-06-30. Rejected for a new baseline.
- Spring Boot 4.1.4: still supported, but 4.2.1 is the current patched line.
- Maven 3.9.16: previous stable line. 3.10.3 is the current recommended 3.x release.
- Maven Wrapper 3.3.4: previous wrapper. 3.4.0 is current and was generated successfully.
