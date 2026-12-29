package io.github.systemsdesignchallenger.ledger.application.port;

import io.github.systemsdesignchallenger.ledger.domain.AccountType;
import io.github.systemsdesignchallenger.ledger.domain.EntryCursor;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerStore {
  record AccountRow(String id, String ownerId, String currency, AccountType type, long balanceMinor, long version) {}

  record JournalRow(UUID id, String sourceId, String actorId, String currency, UUID reversesJournalId, Instant postedAt) {}

  record EntryRow(UUID id, UUID journalId, String accountId, long amountMinor, Instant postedAt) {}

  record IdempotencyRow(String requestHash, int responseStatus, String responseBody) {}

  record ReconciliationRow(String accountId, long projectedMinor, long computedMinor, boolean matched) {}

  Optional<AccountRow> findAccount(String accountId);

  List<AccountRow> lockAccounts(List<String> accountIds);

  void insertJournal(JournalRow journal);

  void insertEntry(EntryRow entry);

  void updateBalance(String accountId, long nextBalance, long expectedVersion);

  Optional<JournalRow> findJournal(UUID id);

  Optional<JournalRow> findJournalBySource(String sourceId);

  boolean reversalExists(UUID journalId);

  List<EntryRow> entriesForJournal(UUID journalId);

  List<EntryRow> pageEntries(String accountId, EntryCursor cursor, int limit);

  Optional<IdempotencyRow> findIdempotency(String actorId, String action, String key);

  void insertIdempotency(String actorId, String action, String key, String hash, int status, String body, Instant at);

  void insertAudit(UUID id, String actorId, String action, UUID journalId, String detail, Instant at);

  List<ReconciliationRow> reconcile();

  int journalCount();

  int entryCount();
}
