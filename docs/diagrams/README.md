# Diagrams

Shared diagrams for the study path. Module architecture and sequence diagrams stay next to the module that owns them. All 18 registered modules keep diagrams in their README files. Portfolio summaries add original overview diagrams in [docs/portfolio/](../portfolio/README.md).

Portuguese: [README.pt-BR.md](README.pt-BR.md)

## Study path

```mermaid
flowchart LR
  W1[Weeks 1-2 fundamentals and reliability]
  W2[Weeks 3-5 data and events]
  W3[Weeks 6-7 Java and operations]
  W4[Weeks 8-10 cases and drills]
  W5[Weeks 11-12 advanced and capstone]
  W1 --> W2 --> W3 --> W4 --> W5
```

## Where diagrams go

| Kind | Location | Status |
| --- | --- | --- |
| Study path | This file | Present |
| Module architecture | Next to the module | Present for the 18 registered modules |
| Module sequence | Next to the module | Present for the 18 registered modules |
| Case study | `case-studies/` canonical folder | Implemented modules keep diagrams in their README |
| Portfolio overviews | [docs/portfolio/](../portfolio/README.md) | Original study diagrams |

Do not paste book figures here.
