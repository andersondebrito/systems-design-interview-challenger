#!/usr/bin/env bash
# Disposable local Compose database only. No production data.
set -euo pipefail
compose_dir="$(cd "$(dirname "$0")/.." && pwd)"
cd "$compose_dir"
dump_file="${TMPDIR:-/tmp}/financial-ledger-drill.dump"

docker compose exec -T postgres pg_dump -U ledger -d financial_ledger -Fc > "$dump_file"
docker compose exec -T postgres psql -U ledger -d postgres -c "DROP DATABASE IF EXISTS financial_ledger_restore;"
docker compose exec -T postgres psql -U ledger -d postgres -c "CREATE DATABASE financial_ledger_restore;"
docker compose exec -T postgres pg_restore -U ledger -d financial_ledger_restore --no-owner < "$dump_file"

src_journals=$(docker compose exec -T postgres psql -U ledger -d financial_ledger -Atc "SELECT count(*) FROM journals;")
dst_journals=$(docker compose exec -T postgres psql -U ledger -d financial_ledger_restore -Atc "SELECT count(*) FROM journals;")
src_cash=$(docker compose exec -T postgres psql -U ledger -d financial_ledger -Atc "SELECT balance_minor FROM account_balances WHERE account_id = 'cash-a';")
dst_cash=$(docker compose exec -T postgres psql -U ledger -d financial_ledger_restore -Atc "SELECT balance_minor FROM account_balances WHERE account_id = 'cash-a';")

echo "source_journals=${src_journals}"
echo "restore_journals=${dst_journals}"
echo "source_cash_a=${src_cash}"
echo "restore_cash_a=${dst_cash}"

if [[ "$src_journals" != "$dst_journals" || "$src_cash" != "$dst_cash" ]]; then
  echo "backup restore mismatch" >&2
  exit 1
fi

docker compose exec -T postgres psql -U ledger -d postgres -c "DROP DATABASE financial_ledger_restore;"
rm -f "$dump_file"
echo "backup_restore_drill=PASS"
