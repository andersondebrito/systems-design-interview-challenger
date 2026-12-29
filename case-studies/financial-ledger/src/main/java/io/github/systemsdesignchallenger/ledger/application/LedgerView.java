package io.github.systemsdesignchallenger.ledger.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class LedgerView {
  private LedgerView() {}

  public record JournalView(
      UUID id,
      String sourceId,
      String actorId,
      String currency,
      UUID reversesJournalId,
      Instant postedAt,
      List<EntryView> entries) {}

  public record EntryView(UUID id, UUID journalId, String accountId, long amountMinor, Instant postedAt) {}

  public record BalanceView(String accountId, String currency, long balanceMinor, long version) {}

  public record EntryPage(List<EntryView> entries, String nextCursor) {}
}
