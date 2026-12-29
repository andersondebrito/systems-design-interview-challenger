package io.github.systemsdesignchallenger.ledger.application;

import io.github.systemsdesignchallenger.ledger.application.port.LedgerStore;
import io.github.systemsdesignchallenger.ledger.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.ledger.domain.AccountId;
import io.github.systemsdesignchallenger.ledger.domain.ActorId;
import io.github.systemsdesignchallenger.ledger.domain.CurrencyCode;
import io.github.systemsdesignchallenger.ledger.domain.EntryCursor;
import io.github.systemsdesignchallenger.ledger.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.ledger.domain.JournalRules;
import io.github.systemsdesignchallenger.ledger.domain.LedgerException;
import io.github.systemsdesignchallenger.ledger.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.ledger.domain.SignedAmount;
import io.github.systemsdesignchallenger.ledger.domain.SourceId;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.ObjectMapper;

public final class LedgerService {
  private final LedgerStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final LedgerMetrics metrics;
  private final RollbackSwitch rollbackSwitch;

  public LedgerService(
      LedgerStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      LedgerMetrics metrics,
      RollbackSwitch rollbackSwitch) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.rollbackSwitch = rollbackSwitch;
  }

  public IdempotentResponse post(ActorId actor, IdempotencyKey key, String sourceId, String currency, List<LineRequest> lines) {
    SourceId source = SourceId.parse(sourceId);
    CurrencyCode parsedCurrency = CurrencyCode.parse(currency);
    List<JournalRules.Line> parsed = parseLines(lines);
    JournalRules.requireBalanced(parsed);
    String fingerprint = RequestFingerprint.of(canonical("POST", source.value(), parsedCurrency.value(), parsed));
    return unitOfWork.call(() -> {
      IdempotentResponse replay = replay(actor.value(), "POST", key.value(), fingerprint);
      if (replay != null) {
        metrics.record("post", "replay");
        return replay;
      }
      if (store.findJournalBySource(source.value()).isPresent()) {
        throw new LedgerException(LedgerException.Kind.CONFLICT, "Source id was already posted");
      }
      LedgerView.JournalView view = apply(actor, source, parsedCurrency, parsed, null);
      String body = write(view);
      store.insertIdempotency(actor.value(), "POST", key.value(), fingerprint, 201, body, clock.instant());
      metrics.record("post", "posted");
      return new IdempotentResponse(201, body);
    });
  }

  public IdempotentResponse reverse(ActorId actor, IdempotencyKey key, UUID journalId) {
    String fingerprint = RequestFingerprint.of("REVERSE\n" + journalId);
    return unitOfWork.call(() -> {
      IdempotentResponse replay = replay(actor.value(), "REVERSE", key.value(), fingerprint);
      if (replay != null) {
        metrics.record("reverse", "replay");
        return replay;
      }
      LedgerStore.JournalRow original = store.findJournal(journalId)
          .orElseThrow(() -> new LedgerException(LedgerException.Kind.NOT_FOUND, "Journal was not found"));
      JournalRules.requireReversible(store.reversalExists(journalId), original.reversesJournalId() != null);
      List<LedgerStore.EntryRow> originalEntries = store.entriesForJournal(journalId);
      List<JournalRules.Line> reversed = originalEntries.stream()
          .map(entry -> new JournalRules.Line(AccountId.parse(entry.accountId()), new SignedAmount(entry.amountMinor()).negate()))
          .toList();
      SourceId source = SourceId.parse("reversal:" + journalId);
      LedgerView.JournalView view = apply(
          actor, source, CurrencyCode.parse(original.currency()), reversed, journalId);
      String body = write(view);
      store.insertIdempotency(actor.value(), "REVERSE", key.value(), fingerprint, 201, body, clock.instant());
      metrics.record("reverse", "posted");
      return new IdempotentResponse(201, body);
    });
  }

  public LedgerView.BalanceView balance(ActorId actor, AccountId accountId, boolean auditor) {
    LedgerStore.AccountRow account = store.findAccount(accountId.value())
        .orElseThrow(() -> new LedgerException(LedgerException.Kind.NOT_FOUND, "Account was not found"));
    requireRead(actor, account, auditor);
    return new LedgerView.BalanceView(account.id(), account.currency(), account.balanceMinor(), account.version());
  }

  public LedgerView.EntryPage entries(ActorId actor, AccountId accountId, String cursorRaw, Integer limitRaw, boolean auditor) {
    LedgerStore.AccountRow account = store.findAccount(accountId.value())
        .orElseThrow(() -> new LedgerException(LedgerException.Kind.NOT_FOUND, "Account was not found"));
    requireRead(actor, account, auditor);
    int limit = limitRaw == null ? 20 : limitRaw;
    if (limit < 1 || limit > 50) {
      throw new LedgerException(LedgerException.Kind.INVALID_REQUEST, "Limit must be between 1 and 50");
    }
    EntryCursor cursor = cursorRaw == null || cursorRaw.isBlank() ? null : EntryCursor.parse(cursorRaw);
    List<LedgerStore.EntryRow> rows = store.pageEntries(accountId.value(), cursor, limit + 1);
    String next = null;
    if (rows.size() > limit) {
      LedgerStore.EntryRow last = rows.get(limit - 1);
      next = new EntryCursor(last.postedAt(), last.id()).encode();
      rows = rows.subList(0, limit);
    }
    return new LedgerView.EntryPage(rows.stream().map(this::toEntry).toList(), next);
  }

  public List<LedgerStore.ReconciliationRow> reconciliation() {
    return store.reconcile();
  }

  public Diagnostics diagnostics() {
    long mismatches = store.reconcile().stream().filter(row -> !row.matched()).count();
    return new Diagnostics(store.journalCount(), store.entryCount(), mismatches);
  }

  private LedgerView.JournalView apply(
      ActorId actor,
      SourceId source,
      CurrencyCode currency,
      List<JournalRules.Line> lines,
      UUID reverses) {
    List<String> ids = lines.stream().map(line -> line.accountId().value()).sorted().toList();
    List<LedgerStore.AccountRow> locked = store.lockAccounts(ids);
    if (locked.size() != ids.size()) {
      throw new LedgerException(LedgerException.Kind.NOT_FOUND, "Account was not found");
    }
    Map<String, LedgerStore.AccountRow> byId = new LinkedHashMap<>();
    for (LedgerStore.AccountRow account : locked) {
      if (!account.ownerId().equals(actor.value())) {
        throw new LedgerException(LedgerException.Kind.NOT_FOUND, "Account was not found");
      }
      if (!account.currency().equals(currency.value())) {
        throw new LedgerException(LedgerException.Kind.CURRENCY_MISMATCH, "Account currency does not match the journal");
      }
      byId.put(account.id(), account);
    }
    Instant now = clock.instant();
    UUID journalId = UUID.randomUUID();
    store.insertJournal(new LedgerStore.JournalRow(
        journalId, source.value(), actor.value(), currency.value(), reverses, now));
    List<LedgerView.EntryView> entries = new ArrayList<>();
    for (JournalRules.Line line : lines) {
      LedgerStore.AccountRow account = byId.get(line.accountId().value());
      long next = SignedAmount.addExact(account.balanceMinor(), line.amount().minorUnits());
      account.type().requireSolvent(next);
      UUID entryId = UUID.randomUUID();
      store.insertEntry(new LedgerStore.EntryRow(entryId, journalId, account.id(), line.amount().minorUnits(), now));
      store.updateBalance(account.id(), next, account.version());
      byId.put(account.id(), new LedgerStore.AccountRow(
          account.id(), account.ownerId(), account.currency(), account.type(), next, account.version() + 1));
      entries.add(new LedgerView.EntryView(entryId, journalId, account.id(), line.amount().minorUnits(), now));
    }
    store.insertAudit(UUID.randomUUID(), actor.value(), reverses == null ? "POST" : "REVERSE", journalId, source.value(), now);
    if (rollbackSwitch.consume()) {
      throw new IllegalStateException("Injected failure before commit");
    }
    entries.sort(Comparator.comparing(LedgerView.EntryView::accountId));
    return new LedgerView.JournalView(
        journalId, source.value(), actor.value(), currency.value(), reverses, now, entries);
  }

  private void requireRead(ActorId actor, LedgerStore.AccountRow account, boolean auditor) {
    if (!auditor && !account.ownerId().equals(actor.value())) {
      throw new LedgerException(LedgerException.Kind.NOT_FOUND, "Account was not found");
    }
  }

  private IdempotentResponse replay(String actor, String action, String key, String fingerprint) {
    return store.findIdempotency(actor, action, key)
        .map(row -> {
          if (!row.requestHash().equals(fingerprint)) {
            throw new LedgerException(
                LedgerException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with a different payload");
          }
          return new IdempotentResponse(row.responseStatus(), row.responseBody());
        })
        .orElse(null);
  }

  private List<JournalRules.Line> parseLines(List<LineRequest> lines) {
    if (lines == null) {
      throw new LedgerException(LedgerException.Kind.INVALID_REQUEST, "Journal needs between 2 and 8 entries");
    }
    return lines.stream()
        .map(line -> new JournalRules.Line(AccountId.parse(line.accountId()), new SignedAmount(line.amountMinor())))
        .toList();
  }

  private String canonical(String action, String sourceId, String currency, List<JournalRules.Line> lines) {
    StringBuilder builder = new StringBuilder(action).append('\n').append(sourceId).append('\n').append(currency);
    lines.stream()
        .sorted(Comparator.comparing(line -> line.accountId().value()))
        .forEach(line -> builder.append('\n').append(line.accountId().value()).append(':').append(line.amount().minorUnits()));
    return builder.toString();
  }

  private LedgerView.EntryView toEntry(LedgerStore.EntryRow row) {
    return new LedgerView.EntryView(row.id(), row.journalId(), row.accountId(), row.amountMinor(), row.postedAt());
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON write failed", ex);
    }
  }

  public record LineRequest(String accountId, long amountMinor) {}

  public record Diagnostics(int journals, int entries, long mismatches) {}
}
