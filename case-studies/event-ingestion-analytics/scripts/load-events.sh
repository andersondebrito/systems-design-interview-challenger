#!/usr/bin/env bash
# Local measurement script. Results are not a throughput or capacity claim.
set -euo pipefail

BASE="${BASE_URL:-http://127.0.0.1:8095}"
USER_NAME="${PRODUCER_USER:-producer-north}"
USER_PASS="${ANALYTICS_PRODUCER_NORTH_PASSWORD:-replace-local-producer-north}"
READER_PASS="${ANALYTICS_READER_NORTH_PASSWORD:-replace-local-reader-north}"
OPERATOR_PASS="${ANALYTICS_OPERATOR_PASSWORD:-replace-local-operator}"

python3 - <<'PY' > /tmp/analytics-load-events.txt
from datetime import datetime, timezone, timedelta
import uuid
now = datetime.now(timezone.utc).replace(microsecond=0)
types = ["PAGE_VIEW", "CLICK", "PURCHASE"]
for i in range(30):
    occurred = (now - timedelta(seconds=i % 20)).strftime("%Y-%m-%dT%H:%M:%SZ")
    print(f"{uuid.uuid4()} {types[i % 3]} {occurred}")
PY

start=$(python3 - <<'PY'
import time
print(time.time())
PY
)

while read -r event_id event_type occurred; do
  curl -sS -m 5 -u "$USER_NAME:$USER_PASS" \
    -H 'Content-Type: application/json' \
    -d "{\"eventId\":\"$event_id\",\"eventType\":\"$event_type\",\"occurredAt\":\"$occurred\"}" \
    "$BASE/api/v1/events" >/dev/null
done < /tmp/analytics-load-events.txt

python3 - <<PY
import time
elapsed = time.time() - float("$start")
print(f"measured_local_elapsed_seconds={elapsed:.3f}")
print("events_posted=30")
PY

sleep 2
curl -sS -m 5 -u "operator:$OPERATOR_PASS" "$BASE/api/v1/ops/diagnostics"
echo
from=$(python3 - <<'PY'
from datetime import datetime, timezone, timedelta
print((datetime.now(timezone.utc) - timedelta(hours=1)).strftime("%Y-%m-%dT%H:%M:%SZ"))
PY
)
to=$(python3 - <<'PY'
from datetime import datetime, timezone, timedelta
print((datetime.now(timezone.utc) + timedelta(minutes=5)).strftime("%Y-%m-%dT%H:%M:%SZ"))
PY
)
curl -sS -m 5 -u "reader-north:$READER_PASS" \
  "$BASE/api/v1/metrics?from=$from&to=$to&bucket=1m"
echo
echo "These figures are local elapsed times and lag snapshots only. They are not a capacity claim."
