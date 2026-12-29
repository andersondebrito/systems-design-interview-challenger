# Diagrams

Shared diagrams for the study path. Module architecture and sequence diagrams stay next to the module that owns them. Implemented case studies include private messaging in `case-studies/private-messaging/`, the social activity feed in `case-studies/social-activity-feed/`, product search in `case-studies/product-search/`, video delivery in `case-studies/video-delivery/`, e-commerce checkout in `case-studies/ecommerce-checkout/`, payment orchestration in `case-studies/payment-orchestration/`, the financial ledger in `case-studies/financial-ledger/`, multi-tenant recruitment in `case-studies/multi-tenant-recruitment/`, ride dispatch in `case-studies/ride-dispatch/`, event ingestion analytics in `case-studies/event-ingestion-analytics/`, vector databases in `artificial-intelligence/vector-databases/`, RAG in `artificial-intelligence/rag/`, and the MCP agent in `artificial-intelligence/mcp/`.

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
| Module architecture | Next to the module | Planned until the module exists |
| Module sequence | Next to the module | Planned until the module exists |
| Case study | `case-studies/` canonical folder | Implemented modules keep diagrams in their README |

Do not paste book figures here.
