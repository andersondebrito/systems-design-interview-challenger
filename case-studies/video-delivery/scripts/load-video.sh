#!/usr/bin/env bash
# Local elapsed-time script only. These figures are not a capacity claim.
set -euo pipefail
base="${1:-http://127.0.0.1:8089}"
user="${2:-owner-a:replace-local-owner-a}"
python3 - <<'PY'
from pathlib import Path
payload = b"SYNTHETIC-TEST-MEDIA-NO-COPYRIGHTED-FOOTAGE"
ftyp = bytes.fromhex("000000186674797069736f6d0000000069736f6d")
mdat = (8 + len(payload)).to_bytes(4, "big") + b"mdat" + payload
Path("/tmp/synthetic-clip.mp4").write_bytes(ftyp + mdat)
PY
size=$(wc -c < /tmp/synthetic-clip.mp4 | tr -d ' ')
start=$(python3 - <<'PY'
import time
print(time.time())
PY
)
for i in $(seq 1 5); do
  session=$(curl -sS -u "$user" -H 'Content-Type: application/json' -H "Idempotency-Key: load-clip-$i" \
    -d "{\"title\":\"load clip $i\",\"contentType\":\"video/mp4\",\"sizeBytes\":$size}" \
    "$base/api/v1/assets")
  url=$(printf '%s' "$session" | python3 -c 'import json,sys; print(json.load(sys.stdin)["uploadUrl"])')
  id=$(printf '%s' "$session" | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')
  curl -sS -o /dev/null -X PUT -H 'Content-Type: video/mp4' --data-binary @/tmp/synthetic-clip.mp4 "$url"
  curl -sS -o /dev/null -u "$user" -X POST "$base/api/v1/assets/$id/complete"
done
end=$(python3 - <<'PY'
import time
print(time.time())
PY
)
python3 - <<PY
print(f"measured_local_elapsed_seconds={float('$end') - float('$start'):.3f}")
print("creates=5")
print("This is a local elapsed time, not a throughput claim.")
PY
