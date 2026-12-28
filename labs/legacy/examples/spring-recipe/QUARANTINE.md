# Quarantine — Spring recipe

This directory is an **unexecuted example**. It is not a Maven reactor module, not on the CI allowlist, and not a green build.

The original README says Maven, Docker, Java 25, and the external services were unavailable when the historical log was produced. No claim is made that `mvn verify` or the Testcontainers tests pass.

## Do not deploy this example

- `application.yml` defaults `server.address` to `127.0.0.1` and the controller uses the constant caller `local-demo`.
- `Dockerfile` sets `BIND_ADDRESS=0.0.0.0`, uses floating image tags, and packages with `-DskipTests`.
- `infra/kubernetes-example.yaml` also sets `BIND_ADDRESS` to `0.0.0.0`.
- `infra/compose.yml` publishes ports on `127.0.0.1`, disables the OpenSearch security plugin, and contains the synthetic password `local-demo-only`.
- That password is **not** copied into `.env.example` or any root deployment file.
- Actuator exposure in the example is `health,metrics` only. It is not a monitoring system.
- `booking.relay.enabled` defaults to `false`. The relay is a single-worker sketch.
- `infra/redis-window.lua` is an untested fixed window. It is not the L03 token bucket.
- The POM parent is Spring Boot `3.5.0`, which is outside this repository's Boot `4.2.1` baseline.

Do not run Compose, Docker, or Kubernetes from this folder as part of the repository setup. Do not register this POM until a later change updates it, binds it to loopback, removes embedded demo credentials from runtime config, and records a real `./mvnw -f ... verify` result.
