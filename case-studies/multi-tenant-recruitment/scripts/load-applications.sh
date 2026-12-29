#!/usr/bin/env bash
# Local timing script only. Not a throughput claim.
set -euo pipefail
base="${BASE_URL:-http://127.0.0.1:8093}"
user="${RECRUIT_USER:-recruiter-north}"
pass="${RECRUIT_PASS:-replace-local-recruiter-north}"
start="$(python3 -c 'import time; print(time.time())')"
job="$(curl -sS -u "${user}:${pass}" -H 'Content-Type: application/json' -H "Idempotency-Key: load-job-$(date +%s)" -d '{"title":"synthetic-load"}' "${base}/api/v1/jobs")"
job_id="$(python3 -c 'import json,sys; print(json.loads(sys.argv[1])["id"])' "${job}")"
curl -sS -u "${user}:${pass}" -H 'Content-Type: application/json' -H "Idempotency-Key: load-apply-$(date +%s)" -d '{"candidateCode":"cand-north-01"}' "${base}/api/v1/jobs/${job_id}/applications" >/dev/null
end="$(python3 -c 'import time; print(time.time())')"
python3 -c 'import sys; print("measured_local_elapsed_seconds=%.3f" % (float(sys.argv[2]) - float(sys.argv[1])))' "${start}" "${end}"
