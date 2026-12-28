#!/usr/bin/env bash
# Local measurement script. Results are not a throughput or capacity claim.
set -euo pipefail

BASE="${BASE_URL:-http://127.0.0.1:8088}"
EDITOR_USER="${EDITOR_USER:-editor-a}"
EDITOR_PASS="${SEARCH_EDITOR_A_PASSWORD:-replace-local-editor-a}"
READER_USER="${READER_USER:-reader-a}"
READER_PASS="${SEARCH_READER_A_PASSWORD:-replace-local-reader-a}"

start=$(python3 - <<'PY'
import time
print(time.time())
PY
)

for i in $(seq 1 20); do
  curl -sS -m 5 -u "$EDITOR_USER:$EDITOR_PASS" \
    -H "Idempotency-Key: load-product-$i" \
    -H 'Content-Type: application/json' \
    -d "{\"sku\":\"SKU-LOAD$i\",\"name\":\"Load notebook $i\",\"description\":\"load notebook\",\"category\":\"office\",\"priceCents\":499,\"visibility\":\"PUBLIC\"}" \
    "$BASE/api/v1/products" >/dev/null
done

for i in $(seq 1 20); do
  curl -sS -m 5 -u "$READER_USER:$READER_PASS" "$BASE/api/v1/search?q=notebook&limit=20" >/dev/null
done

python3 - <<PY
import time
elapsed = time.time() - float("$start")
print(f"measured_local_elapsed_seconds={elapsed:.3f}")
print("products_created=20")
print("search_reads=20")
print("note=local measurement only; not a capacity claim")
PY
