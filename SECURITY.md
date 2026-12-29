# Security

This repository is a local study companion. It is not a production service.

## Reporting

If you find a vulnerability in original source code here, report it privately to the repository owner. Do not open a public issue that includes exploit details, secrets, or personal data.

No public security contact URL is published yet. `UNRESOLVED`

## Local rules

- Bind services to loopback.
- Keep credentials in environment variables or local ignored files.
- Use only synthetic development users.
- Limit auth bypass to the test profile.
- Do not commit `.env`, real customer data, or production credentials.
- Do not expose debug endpoints or broad CORS.
- Integration tests that need Docker must fail when Docker is required and absent. Do not replace them with mocks.

## Supported versions

Only the current default branch of this companion is in scope. A GitHub remote named `origin` already exists. This increment does not push, tag, or publish. Public visibility remains an owner decision.
