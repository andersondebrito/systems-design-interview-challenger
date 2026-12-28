#!/usr/bin/env bash
# Local measurement script. Results are not a throughput or capacity claim.
set -euo pipefail

BASE="${BASE_URL:-http://127.0.0.1:8087}"
AUTHOR_USER="${AUTHOR_USER:-client-a}"
AUTHOR_PASS="${FEED_CLIENT_A_PASSWORD:-replace-local-client-a}"
READER_USER="${READER_USER:-client-b}"
READER_PASS="${FEED_CLIENT_B_PASSWORD:-replace-local-client-b}"

curl -sS -m 5 -u "$READER_USER:$READER_PASS" -X POST "$BASE/api/v1/follows/$AUTHOR_USER" >/dev/null

start=$(python3 - <<'PY'
import time
print(time.time())
PY
)

for i in $(seq 1 20); do
  curl -sS -m 5 -u "$AUTHOR_USER:$AUTHOR_PASS" \
    -H "Idempotency-Key: load-post-$i" \
    -H 'Content-Type: application/json' \
    -d "{\"text\":\"load $i\"}" \
    "$BASE/api/v1/posts" >/dev/null
done

for i in $(seq 1 20); do
  curl -sS -m 5 -u "$READER_USER:$READER_PASS" "$BASE/api/v1/feed?limit=20" >/dev/null
done

python3 - <<PY
import time
elapsed = time.time() - float("$start")
print(f"measured_local_elapsed_seconds={elapsed:.3f}")
print("posts_created=20")
print("feed_reads=20")
print("note=local measurement only; not a capacity claim")
PY
