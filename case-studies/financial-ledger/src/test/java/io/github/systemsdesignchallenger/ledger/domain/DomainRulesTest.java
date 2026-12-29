package io.github.systemsdesignchallenger.ledger.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void signedAmountsRejectZeroAndOverflowBounds() {
    assertEquals(-250, new SignedAmount(-250).minorUnits());
    assertThrows(LedgerException.class, () -> new SignedAmount(0));
    assertThrows(LedgerException.class, () -> new SignedAmount(1_000_001));
    assertThrows(LedgerException.class, () -> SignedAmount.addExact(Long.MAX_VALUE, 1));
    assertEquals("USD", CurrencyCode.parse("USD").value());
    assertThrows(LedgerException.class, () -> CurrencyCode.parse("GBP"));
  }

  @Test
  void journalMustBalanceAndCashCannotGoNegative() {
    JournalRules.requireBalanced(List.of(
        new JournalRules.Line(AccountId.parse("cash-a"), new SignedAmount(-100)),
        new JournalRules.Line(AccountId.parse("cash-b"), new SignedAmount(100))));
    LedgerException unbalanced = assertThrows(
        LedgerException.class,
        () -> JournalRules.requireBalanced(List.of(
            new JournalRules.Line(AccountId.parse("cash-a"), new SignedAmount(-100)),
            new JournalRules.Line(AccountId.parse("cash-b"), new SignedAmount(90)))));
    assertEquals(LedgerException.Kind.UNBALANCED, unbalanced.kind());
    AccountType.CASH.requireSolvent(0);
    assertThrows(LedgerException.class, () -> AccountType.CASH.requireSolvent(-1));
    AccountType.EQUITY.requireSolvent(-500);
    JournalRules.requireReversible(false, false);
    assertThrows(LedgerException.class, () -> JournalRules.requireReversible(true, false));
    assertThrows(LedgerException.class, () -> JournalRules.requireReversible(false, true));
  }

  @Test
  void keysetCursorRoundTripAndRejectsGarbage() {
    EntryCursor cursor = new EntryCursor(Instant.parse("2026-12-29T12:00:00Z"), UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"));
    assertEquals(cursor, EntryCursor.parse(cursor.encode()));
    assertThrows(LedgerException.class, () -> EntryCursor.parse("not-a-cursor"));
    assertTrue(AccountId.parse("cash-a").compareTo(AccountId.parse("cash-b")) < 0);
    assertEquals(64, RequestFingerprint.of("POST").length());
  }
}
