# Retention and deletion policy

This policy is for the local study module.

- `HIRED` applications are retained.
- `REJECTED` applications older than 30 days may be deleted by the tenant admin of that tenant.
- Deletion removes the application history for those rejected rows, then the application.
- An audit row records the retention action. Audit rows are not deleted by this policy.
- Outbox and inbox rows are retained for the life of the local database.
- The other tenant is not affected.

The cutoff uses the injected clock minus `app.retention.rejected-after`.
