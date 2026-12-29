# Reconciliation runbook

Synthetic records only. This is a local study procedure, not a processor operations guide.

1. `GET /api/v1/ops/reconciliation` as `reviewer`. Rows with `UNKNOWN` need a provider status lookup.
2. `POST /api/v1/ops/payments/{id}/reconcile` looks up the latest provider operation key.
3. If the fake provider stored `AUTHORIZED`, `CAPTURED`, `REFUNDED`, or `DECLINED`, the payment moves once to that resolved state.
4. If the lookup is still missing, the attempt count increases. After three unresolved attempts the payment is marked `manualReview`.
5. Do not retry authorize, capture, or refund while the payment is `UNKNOWN`. Replay the original `Idempotency-Key` to read the stored ambiguous response, then reconcile.

Backoff used by the worker is one second between scans. The budget is three attempts. Manual review is a reviewer action, not an automatic capture.
