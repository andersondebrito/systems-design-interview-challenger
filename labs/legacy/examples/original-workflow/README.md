# Original workflow — illustrative only

`test.yml` is the workflow that shipped with the labs archive. It is not installed as an active root workflow.

It was left unchanged, including:

- floating action tags (`actions/checkout@v4`, `actions/setup-java@v4`, `actions/setup-python@v5`)
- `ubuntu-latest`
- a second job that runs `mvn -B -f spring-recipe/pom.xml verify`

That second job is not imported. The Spring recipe has no recorded successful build. The active check is `.github/workflows/legacy-labs.yml`, which runs only `bash run-tests.sh` from `labs/legacy`.
