# Evidence — study roadmap and theme indexes

- Date: 2026-12-28
- Scope: documentation only
- Tests: NOT RUN. This change adds no application code.

## Checks

| Check | Result |
| --- | --- |
| Relative Markdown links under the repository | 64 Markdown files, 259 relative links, 0 missing |
| Official pages fetched on 2026-12-28 | Listed below |
| ACM Little's law page | HTTP 403. Marked unverified |
| New tests or benchmarks | NOT RUN. No numbers were invented |

## Sources fetched

| URL | Result on 2026-12-28 |
| --- | --- |
| https://www.postgresql.org/docs/18/transaction-iso.html | HTTP 200. PostgreSQL 18 isolation page |
| https://www.postgresql.org/docs/current/transaction-iso.html | Fetched. The page title was PostgreSQL 19, so versioned 18 docs are the claim source for the pinned image |
| https://kubernetes.io/docs/tasks/configure-pod-container/configure-liveness-readiness-startup-probes/ | Fetched. Readiness removes traffic; liveness restarts the container |
| https://kafka.apache.org/documentation/ | Fetched. Footer records the 4.4 documentation line |
| https://redis.io/docs/latest/develop/ | Fetched |
| https://redis.io/legal/licenses/ | HTTP 200 on 2026-12-28. Tri-license note is also in [docs/THIRD-PARTY.md](../THIRD-PARTY.md) |
| https://docs.opensearch.org/latest/ | Fetched. Landing page only; 3.10.1 mapping behavior not claimed |
| https://www.rfc-editor.org/rfc/rfc9457.html | HTTP 200 |
| https://docs.oracle.com/en/java/javase/21/ | Fetched |
| https://docs.spring.io/spring-boot/4.2.1/system-requirements.html | Fetched. Java 17 through 27 |
| https://docs.spring.io/spring-boot/4.2.1/reference/actuator/endpoints.html | Redirects to https://docs.spring.io/spring-boot/reference/actuator/endpoints.html, HTTP 200 |
| https://docs.docker.com/compose/ | Fetched |
| https://docs.docker.com/get-started/ | Fetched |
| https://owasp.org/www-community/Threat_Modeling | Fetched |
| https://www.w3.org/TR/trace-context/ | HTTP 200 |
| https://opentelemetry.io/docs/specs/otel/trace/api/ | HTTP 200 |
| https://groups.csail.mit.edu/tds/papers/Gilbert/Brewer2.pdf | HTTP 200 |
| https://www.cs.berkeley.edu/~brewer/cs262b-2004/PODC-keynote.pdf | HTTP 301, content fetched |
| https://dbmsmusings.blogspot.com/2010/04/problems-with-cap-and-yahoos-little.html | HTTP 200 |
| https://dl.acm.org/doi/10.1145/1435417.1435432 | HTTP 403. Unverified |

## Commands

Relative link check, from the repository root, skipping `.git`, `.idea`, `.local-input`, `.local-prompts`, and `target`:

```text
markdown files: 64
relative links checked: 259
missing: 0
```

Redis licenses URL:

```text
curl -sI https://redis.io/legal/licenses/
HTTP 200
```

## Status

- Overall: documentation PASS for link and source checks
- Application tests: NOT RUN
- External CI: NOT RUN
