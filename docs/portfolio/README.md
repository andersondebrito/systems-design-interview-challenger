# Portfolio

Original study summaries for the runnable modules in this repository. These pages are not book chapters, questionnaires, or answer keys.

Portuguese: [README.pt-BR.md](README.pt-BR.md)

Author: Anderson de Brito Oliveira. Companion to *Systems Design Interview Challenger*.

Amazon URL: `UNRESOLVED`. Cover art is omitted until the owner supplies approved art and permission.

## How to read a page

Each summary names the data owner, one rejected alternative, a constraint, interview questions written for this repository, the recorded failure drill, and the measured evidence. Labs remain educational models and do not prove the services.

## Pages

- [Case studies](case-studies.md)
- [AI modules](ai.md)
- [Verification matrix](../evidence/verification-matrix.md)
- [Release checklist](../release/checklist.md)

## Status

All 18 registered modules are **integration-tested** on 2026-12-29. Remaining unnamed case studies are **planned**. Original source code is licensed under the Apache License 2.0. Public release is **blocked** on the remaining gates in the checklist.

```mermaid
flowchart TB
  Reader[Study reader]
  Portfolio[docs/portfolio]
  Modules[Registered modules]
  Evidence[docs/evidence]
  Reader --> Portfolio
  Portfolio --> Modules
  Portfolio --> Evidence
```
