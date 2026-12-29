#!/usr/bin/env bash
# Local elapsed-time script only. These numbers are not a capacity claim.
set -euo pipefail
base="${BASE_URL:-http://127.0.0.1:8092}"
user="${LEDGER_USER:-owner-a}"
password="${LEDGER_PASSWORD:-replace-local-owner-a}"
start=$(python3 - <<'PY'
import time
print(time.time())
PY
)
curl -sS -u "${user}:${password}" \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: load-fund-1' \
  -d '{"sourceId":"source-load-fund","currency":"USD","entries":[{"accountId":"equity-a","amountMinor":-500},{"accountId":"cash-a","amountMinor":500}]}' \
  "${base}/api/v1/journals" >/dev/null
for i in 1 2 3 4 5; do
  curl -sS -u "${user}:${password}" \
    -H 'Content-Type: application/json' \
    -H "Idempotency-Key: load-xfer-${i}" \
    -d "{\"sourceId\":\"source-load-${i}\",\"currency\":\"USD\",\"entries\":[{\"accountId\":\"cash-a\",\"amountMinor\":-10},{\"accountId\":\"cash-b\",\"amountMinor\":10}]}" \
    "${base}/api/v1/journals" >/dev/null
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
print("posts=6")
PY
