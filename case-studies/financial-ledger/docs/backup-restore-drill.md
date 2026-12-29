# Backup and restore drill — disposable Compose database

This drill uses only the local Compose database. It does not touch production data.

1. Start Compose from the README with `POSTGRES_HOST_PORT=5442`.
2. Start the application and post at least one synthetic journal.
3. Run `bash scripts/backup-restore-drill.sh`.
4. The script dumps `financial_ledger`, restores into `financial_ledger_restore`, and compares journal counts and `cash-a` balances.
5. Drop the restore database when the comparison matches.

Expected limit: this is a local dump and restore of synthetic rows. It is not a disaster-recovery guarantee.
