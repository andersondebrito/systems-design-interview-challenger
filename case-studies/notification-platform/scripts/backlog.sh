#!/usr/bin/env bash
set -euo pipefail
# Local backlog view. Requires the app on loopback and operator credentials.
curl -sS -u "${NOTIFICATION_OPERATOR:-operator}:${NOTIFICATION_OPERATOR_PASSWORD:?}" \
  http://127.0.0.1:${APP_PORT:-8083}/api/v1/ops/backlog
echo
