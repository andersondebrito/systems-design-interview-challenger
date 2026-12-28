# Sample queries

These calls use the synthetic local users from the module README. They are examples, not a load test.

Create a public notebook and a tenant-only ledger:

```bash
curl -sS -u editor-a:replace-local-editor-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: sample-notebook-1' \
  -d '{"sku":"SKU-NOTE","name":"Studio notebook","description":"lined notebook","category":"office","priceCents":499,"visibility":"PUBLIC"}' \
  http://127.0.0.1:8088/api/v1/products

curl -sS -u editor-a:replace-local-editor-a \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: sample-ledger-1' \
  -d '{"sku":"SKU-LEDGER","name":"Private ledger","description":"tenant ledger","category":"office","priceCents":1299,"visibility":"TENANT"}' \
  http://127.0.0.1:8088/api/v1/products
```

Search with a category filter. Wait until the indexer has applied the events, or call reindex if diagnostics show lag.

```bash
curl -sS -u reader-a:replace-local-reader-a \
  "http://127.0.0.1:8088/api/v1/search?q=notebook&category=office&limit=10"
```

The other tenant can see the public notebook and cannot see the tenant ledger:

```bash
curl -sS -u reader-b:replace-local-reader-b \
  "http://127.0.0.1:8088/api/v1/search?q=notebook&limit=10"

curl -sS -u reader-b:replace-local-reader-b \
  "http://127.0.0.1:8088/api/v1/search?q=ledger&limit=10"
```

Walk the next page with the returned cursor:

```bash
curl -sS -u reader-a:replace-local-reader-a \
  "http://127.0.0.1:8088/api/v1/search?q=office&limit=1&cursor=CURSOR"
```

Rejected queries:

```bash
curl -sS -u reader-a:replace-local-reader-a \
  "http://127.0.0.1:8088/api/v1/search?q=%7B%22match_all%22%3A%7B%7D%7D"
```

The service returns `400`. Raw OpenSearch DSL is not accepted.
