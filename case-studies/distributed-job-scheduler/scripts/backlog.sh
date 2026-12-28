#!/usr/bin/env bash
set -euo pipefail
port="${APP_PORT:-8084}"
password="${SCHEDULER_OPERATOR_PASSWORD:?SCHEDULER_OPERATOR_PASSWORD is required}"
curl -sS -u "operator:${password}" "http://127.0.0.1:${port}/api/v1/ops/backlog"
echo
