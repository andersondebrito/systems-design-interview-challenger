# Privacy threat model

- Date: 2026-12-28
- Module: `case-studies/private-messaging`
- Scope: local study service. Not a production review.

This module does not provide end-to-end encryption. Bodies are stored in PostgreSQL as plaintext. A real deployment would use TLS in transit. Local Compose and the app bind to loopback and speak HTTP.

## Assets

- Message text
- Conversation membership
- Read watermarks
- Synthetic credentials

## Threats and handling

| Threat | Handling in this module |
| --- | --- |
| Unauthenticated read or send | HTTP Basic. Missing credentials return `401` |
| Non-member reads a conversation | Membership check. Response is `404` `Conversation not found` |
| Client forges another sender | Sender is the authenticated principal, not a body field |
| Retry duplicates a message | Unique sender and `clientMessageId` |
| Logs leak message text | Logs record ids and sequence only |
| Kafka payload leaks message text | `message.persisted` omits text |
| Metrics leak PII | `messaging_operations` labels are `action` and `outcome` |
| Operator or disk access reads bodies | Accepted for this study module. No encryption at rest |
| Network observer on a real deployment | TLS is required outside this local loopback demo |
| Retention keeps bodies forever | Policy is 30 days. Automatic purge is not implemented |

## Out of scope

- End-to-end encryption, key exchange, and client-side storage
- Multi-device fan-out and presence
- Abuse reporting and legal hold
- Public internet exposure
