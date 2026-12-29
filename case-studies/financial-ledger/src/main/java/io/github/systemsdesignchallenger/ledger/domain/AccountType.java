package io.github.systemsdesignchallenger.ledger.domain;

public enum AccountType {
  CASH,
  EQUITY;

  public void requireSolvent(long nextBalance) {
    if (this == CASH && nextBalance < 0) {
      throw new LedgerException(LedgerException.Kind.INSUFFICIENT_FUNDS, "Cash account cannot go negative");
    }
  }
}
