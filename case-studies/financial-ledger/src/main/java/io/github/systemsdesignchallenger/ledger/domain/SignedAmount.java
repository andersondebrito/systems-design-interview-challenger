package io.github.systemsdesignchallenger.ledger.domain;

public record SignedAmount(long minorUnits) {
  public static final long MAX_ABS = 1_000_000L;

  public SignedAmount {
    if (minorUnits == 0 || minorUnits < -MAX_ABS || minorUnits > MAX_ABS) {
      throw new LedgerException(
          LedgerException.Kind.INVALID_REQUEST, "Amount must be a non-zero minor-unit value within bounds");
    }
  }

  public SignedAmount negate() {
    return new SignedAmount(-minorUnits);
  }

  public static long addExact(long left, long right) {
    try {
      return Math.addExact(left, right);
    } catch (ArithmeticException ex) {
      throw new LedgerException(LedgerException.Kind.OVERFLOW, "Balance overflow");
    }
  }
}
