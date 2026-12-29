# Manual reconciliation runbook

Use this only for `RECONCILIATION_REQUIRED`. The payment fake may have captured after the caller saw a timeout. Do not mark the checkout paid, and do not void, until lookup is explicit.

## Authorization

Only the synthetic `operator` principal may call:

```bash
curl -sS -u operator:replace-local-operator \
  http://127.0.0.1:8090/api/v1/ops/diagnostics
```

A buyer receives `403` on `/api/v1/ops/**`.

## Steps

1. Read the checkout as the owner and confirm `RECONCILIATION_REQUIRED`.
2. Confirm the operator identity. Do not paste credentials into tickets.
3. Look up the fake intent through the operator decision path. The service looks up `payment.intents` by the stable charge step ID.
4. If the intent is `CAPTURED` and the goods should stay sold, reconcile with `MARK_PAID`.
5. If the intent is missing or declined, or a captured charge must be reversed, reconcile with `VOID_AND_RELEASE`. Void runs only when lookup shows `CAPTURED`.
6. If lookup is still unknown, leave the checkout in `RECONCILIATION_REQUIRED`.

```bash
curl -sS -u operator:replace-local-operator \
  -H 'Content-Type: application/json' \
  -d '{"decision":"MARK_PAID"}' \
  http://127.0.0.1:8090/api/v1/ops/checkouts/CHECKOUT_ID/reconcile
```

## Irreversible steps

- A successful fake capture is not undone by buyer cancel.
- Automatic compensation never voids a captured payment.
- Inventory stays reserved while reconciliation is open, so the same units cannot be sold twice.
