#!/usr/bin/env bash
# Local elapsed-time script only. These numbers are not a capacity claim.
set -euo pipefail
base="${BASE_URL:-http://127.0.0.1:8091}"
user="${PAYMENT_USER:-merchant-a}"
password="${PAYMENT_PASSWORD:-replace-local-merchant-a}"
start=$(python3 - <<'PY'
import time
print(time.time())
PY
)
for i in 1 2 3 4 5; do
  curl -sS -u "${user}:${password}" \
    -H 'Content-Type: application/json' \
    -H "Idempotency-Key: load-payment-${i}" \
    -d '{"currency":"USD","amountMinor":250}' \
    "${base}/api/v1/payments" >/dev/null
done
end=$(python3 - <<'PY'
import time
print(time.time())
PY
)
python3 - <<PY
start = float("${start}")
end = float("${end}")
print(f"measured_local_elapsed_seconds={end - start:.3f}")
print("creates=5")
PY
