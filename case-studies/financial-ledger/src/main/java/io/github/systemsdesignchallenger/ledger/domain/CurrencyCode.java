package io.github.systemsdesignchallenger.ledger.domain;

public record CurrencyCode(String value) {
  public CurrencyCode {
    if (!"USD".equals(value) && !"EUR".equals(value)) {
      throw new LedgerException(LedgerException.Kind.INVALID_REQUEST, "Currency must be USD or EUR");
    }
  }

  public static CurrencyCode parse(String value) {
    return new CurrencyCode(value);
  }
}
