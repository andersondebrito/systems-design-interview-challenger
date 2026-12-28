#!/usr/bin/env bash
# Local two-client demonstration. Not a throughput claim.
set -euo pipefail

base="${BASE_URL:-http://127.0.0.1:8081}"
pass_a="${RATE_LIMITER_CLIENT_A_PASSWORD:?set RATE_LIMITER_CLIENT_A_PASSWORD}"
pass_b="${RATE_LIMITER_CLIENT_B_PASSWORD:?set RATE_LIMITER_CLIENT_B_PASSWORD}"

admit() {
  local user="$1"
  local pass="$2"
  curl -sS -o /tmp/rate-limiter-demo.json -w '%{http_code}' \
    -u "${user}:${pass}" \
    -H 'Content-Type: application/json' \
    -d '{"policy":"demo","cost":1}' \
    "${base}/api/v1/admissions"
}

echo "client-a demo admissions"
for i in 1 2 3 4 5 6; do
  code="$(admit client-a "${pass_a}")"
  echo "client-a request=${i} status=${code} body=$(cat /tmp/rate-limiter-demo.json)"
done

echo "client-b independent admission"
code="$(admit client-b "${pass_b}")"
echo "client-b status=${code} body=$(cat /tmp/rate-limiter-demo.json)"
