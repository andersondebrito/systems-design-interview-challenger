package io.github.systemsdesignchallenger.ledger.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class JournalRules {
  private JournalRules() {}

  public record Line(AccountId accountId, SignedAmount amount) {}

  public static void requireBalanced(List<Line> lines) {
    if (lines == null || lines.size() < 2 || lines.size() > 8) {
      throw new LedgerException(LedgerException.Kind.INVALID_REQUEST, "Journal needs between 2 and 8 entries");
    }
    Set<String> accounts = new HashSet<>();
    long sum = 0;
    for (Line line : lines) {
      if (!accounts.add(line.accountId().value())) {
        throw new LedgerException(LedgerException.Kind.INVALID_REQUEST, "Journal cannot repeat an account");
      }
      sum = SignedAmount.addExact(sum, line.amount().minorUnits());
    }
    if (sum != 0) {
      throw new LedgerException(LedgerException.Kind.UNBALANCED, "Journal entries must sum to zero");
    }
  }

  public static void requireReversible(boolean alreadyReversed, boolean isReversal) {
    if (alreadyReversed) {
      throw new LedgerException(LedgerException.Kind.CONFLICT, "Journal was already reversed");
    }
    if (isReversal) {
      throw new LedgerException(LedgerException.Kind.CONFLICT, "A reversal journal cannot be reversed");
    }
  }
}
