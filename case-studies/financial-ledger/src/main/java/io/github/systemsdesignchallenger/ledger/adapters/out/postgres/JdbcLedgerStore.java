package io.github.systemsdesignchallenger.ledger.adapters.out.postgres;

import io.github.systemsdesignchallenger.ledger.application.port.LedgerStore;
import io.github.systemsdesignchallenger.ledger.domain.AccountType;
import io.github.systemsdesignchallenger.ledger.domain.EntryCursor;
import io.github.systemsdesignchallenger.ledger.domain.LedgerException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcLedgerStore implements LedgerStore {
  private final JdbcClient jdbc;

  public JdbcLedgerStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<AccountRow> findAccount(String accountId) {
    return jdbc.sql("""
            SELECT a.id, a.owner_id, a.currency, a.account_type, b.balance_minor, b.version
            FROM accounts a
            JOIN account_balances b ON b.account_id = a.id
            WHERE a.id = :id
            """)
        .param("id", accountId)
        .query(this::mapAccount)
        .optional();
  }

  @Override
  public List<AccountRow> lockAccounts(List<String> accountIds) {
    List<AccountRow> locked = new ArrayList<>();
    for (String accountId : accountIds.stream().sorted().toList()) {
      jdbc.sql("""
              SELECT a.id, a.owner_id, a.currency, a.account_type, b.balance_minor, b.version
              FROM accounts a
              JOIN account_balances b ON b.account_id = a.id
              WHERE a.id = :id
              FOR UPDATE OF b
              """)
          .param("id", accountId)
          .query(this::mapAccount)
          .optional()
          .ifPresent(locked::add);
    }
    return locked;
  }

  @Override
  public void insertJournal(JournalRow journal) {
    jdbc.sql("""
            INSERT INTO journals (id, source_id, actor_id, currency, reverses_journal_id, posted_at)
            VALUES (:id, :source, :actor, :currency, :reverses, :posted)
            """)
        .param("id", journal.id())
        .param("source", journal.sourceId())
        .param("actor", journal.actorId())
        .param("currency", journal.currency())
        .param("reverses", journal.reversesJournalId())
        .param("posted", Timestamp.from(journal.postedAt()))
        .update();
  }

  @Override
  public void insertEntry(EntryRow entry) {
    jdbc.sql("""
            INSERT INTO journal_entries (id, journal_id, account_id, amount_minor, posted_at)
            VALUES (:id, :journal, :account, :amount, :posted)
            """)
        .param("id", entry.id())
        .param("journal", entry.journalId())
        .param("account", entry.accountId())
        .param("amount", entry.amountMinor())
        .param("posted", Timestamp.from(entry.postedAt()))
        .update();
  }

  @Override
  public void updateBalance(String accountId, long nextBalance, long expectedVersion) {
    int updated = jdbc.sql("""
            UPDATE account_balances
            SET balance_minor = :balance, version = version + 1
            WHERE account_id = :id AND version = :version
            """)
        .param("balance", nextBalance)
        .param("id", accountId)
        .param("version", expectedVersion)
        .update();
    if (updated != 1) {
      throw new LedgerException(LedgerException.Kind.CONFLICT, "Account balance changed concurrently");
    }
  }

  @Override
  public Optional<JournalRow> findJournal(UUID id) {
    return jdbc.sql("""
            SELECT id, source_id, actor_id, currency, reverses_journal_id, posted_at
            FROM journals WHERE id = :id
            """)
        .param("id", id)
        .query(this::mapJournal)
        .optional();
  }

  @Override
  public Optional<JournalRow> findJournalBySource(String sourceId) {
    return jdbc.sql("""
            SELECT id, source_id, actor_id, currency, reverses_journal_id, posted_at
            FROM journals WHERE source_id = :source
            """)
        .param("source", sourceId)
        .query(this::mapJournal)
        .optional();
  }

  @Override
  public boolean reversalExists(UUID journalId) {
    return jdbc.sql("SELECT count(*) FROM journals WHERE reverses_journal_id = :id")
        .param("id", journalId)
        .query(Integer.class)
        .single() > 0;
  }

  @Override
  public List<EntryRow> entriesForJournal(UUID journalId) {
    return jdbc.sql("""
            SELECT id, journal_id, account_id, amount_minor, posted_at
            FROM journal_entries WHERE journal_id = :id
            ORDER BY account_id
            """)
        .param("id", journalId)
        .query(this::mapEntry)
        .list();
  }

  @Override
  public List<EntryRow> pageEntries(String accountId, EntryCursor cursor, int limit) {
    if (cursor == null) {
      return jdbc.sql("""
              SELECT id, journal_id, account_id, amount_minor, posted_at
              FROM journal_entries
              WHERE account_id = :account
              ORDER BY posted_at DESC, id DESC
              LIMIT :limit
              """)
          .param("account", accountId)
          .param("limit", limit)
          .query(this::mapEntry)
          .list();
    }
    return jdbc.sql("""
            SELECT id, journal_id, account_id, amount_minor, posted_at
            FROM journal_entries
            WHERE account_id = :account
              AND (posted_at, id) < (:posted, :id)
            ORDER BY posted_at DESC, id DESC
            LIMIT :limit
            """)
        .param("account", accountId)
        .param("posted", Timestamp.from(cursor.postedAt()))
        .param("id", cursor.entryId())
        .param("limit", limit)
        .query(this::mapEntry)
        .list();
  }

  @Override
  public Optional<IdempotencyRow> findIdempotency(String actorId, String action, String key) {
    return jdbc.sql("""
            SELECT request_hash, response_status, response_body
            FROM idempotency_records
            WHERE actor_id = :actor AND action = :action AND idempotency_key = :key
            """)
        .param("actor", actorId)
        .param("action", action)
        .param("key", key)
        .query((rs, row) -> new IdempotencyRow(
            rs.getString("request_hash"),
            rs.getInt("response_status"),
            rs.getString("response_body")))
        .optional();
  }

  @Override
  public void insertIdempotency(
      String actorId, String action, String key, String hash, int status, String body, Instant at) {
    jdbc.sql("""
            INSERT INTO idempotency_records
              (actor_id, action, idempotency_key, request_hash, response_status, response_body, created_at)
            VALUES
              (:actor, :action, :key, :hash, :status, :body, :at)
            """)
        .param("actor", actorId)
        .param("action", action)
        .param("key", key)
        .param("hash", hash)
        .param("status", status)
        .param("body", body)
        .param("at", Timestamp.from(at))
        .update();
  }

  @Override
  public void insertAudit(UUID id, String actorId, String action, UUID journalId, String detail, Instant at) {
    jdbc.sql("""
            INSERT INTO audit_log (id, actor_id, action, journal_id, detail, created_at)
            VALUES (:id, :actor, :action, :journal, :detail, :at)
            """)
        .param("id", id)
        .param("actor", actorId)
        .param("action", action)
        .param("journal", journalId)
        .param("detail", detail)
        .param("at", Timestamp.from(at))
        .update();
  }

  @Override
  public List<ReconciliationRow> reconcile() {
    return jdbc.sql("""
            SELECT a.id AS account_id,
                   b.balance_minor AS projected_minor,
                   COALESCE(SUM(e.amount_minor), 0) AS computed_minor
            FROM accounts a
            JOIN account_balances b ON b.account_id = a.id
            LEFT JOIN journal_entries e ON e.account_id = a.id
            GROUP BY a.id, b.balance_minor
            ORDER BY a.id
            """)
        .query((rs, row) -> {
          long projected = rs.getLong("projected_minor");
          long computed = rs.getLong("computed_minor");
          return new ReconciliationRow(rs.getString("account_id"), projected, computed, projected == computed);
        })
        .list();
  }

  @Override
  public int journalCount() {
    return jdbc.sql("SELECT count(*) FROM journals").query(Integer.class).single();
  }

  @Override
  public int entryCount() {
    return jdbc.sql("SELECT count(*) FROM journal_entries").query(Integer.class).single();
  }

  private AccountRow mapAccount(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new AccountRow(
        rs.getString("id"),
        rs.getString("owner_id"),
        rs.getString("currency"),
        AccountType.valueOf(rs.getString("account_type")),
        rs.getLong("balance_minor"),
        rs.getLong("version"));
  }

  private JournalRow mapJournal(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new JournalRow(
        rs.getObject("id", UUID.class),
        rs.getString("source_id"),
        rs.getString("actor_id"),
        rs.getString("currency"),
        rs.getObject("reverses_journal_id", UUID.class),
        rs.getTimestamp("posted_at").toInstant());
  }

  private EntryRow mapEntry(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new EntryRow(
        rs.getObject("id", UUID.class),
        rs.getObject("journal_id", UUID.class),
        rs.getString("account_id"),
        rs.getLong("amount_minor"),
        rs.getTimestamp("posted_at").toInstant());
  }
}
