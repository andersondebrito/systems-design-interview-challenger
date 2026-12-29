#!/usr/bin/env bash
# Local measurement script. Results are not a throughput or capacity claim.
set -euo pipefail

BASE="${BASE_URL:-http://127.0.0.1:8094}"
DRIVER_USER="${DRIVER_USER:-driver-a}"
DRIVER_PASS="${DISPATCH_DRIVER_A_PASSWORD:-replace-local-driver-a}"
RIDER_USER="${RIDER_USER:-rider-a}"
RIDER_PASS="${DISPATCH_RIDER_A_PASSWORD:-replace-local-rider-a}"

now=$(python3 - <<'PY'
from datetime import datetime, timezone
print(datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
PY
)

curl -sS -m 5 -u "$DRIVER_USER:$DRIVER_PASS" \
  -H 'Content-Type: application/json' \
  -d "{\"latitude\":0.0,\"longitude\":0.0,\"sequence\":1,\"recordedAt\":\"$now\"}" \
  "$BASE/api/v1/drivers/me/location" >/dev/null

start=$(python3 - <<'PY'
import time
print(time.time())
PY
)

for i in $(seq 1 20); do
  curl -sS -m 5 -u "$RIDER_USER:$RIDER_PASS" \
    -H "Idempotency-Key: load-ride-$i" \
    -H 'Content-Type: application/json' \
    -d '{"pickupLatitude":0.0,"pickupLongitude":0.0}' \
    "$BASE/api/v1/rides" >/dev/null
done

python3 - <<PY
import time
elapsed = time.time() - float("$start")
print(f"measured_local_elapsed_seconds={elapsed:.3f}")
print("rides_created=20")
print("note=local measurement only; not a capacity claim")
PY
