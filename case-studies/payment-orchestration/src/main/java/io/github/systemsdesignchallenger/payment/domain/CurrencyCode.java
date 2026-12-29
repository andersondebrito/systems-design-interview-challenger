package io.github.systemsdesignchallenger.payment.domain;

public record CurrencyCode(String value) {
  public CurrencyCode {
    if (!"USD".equals(value)) {
      throw new PaymentException(PaymentException.Kind.INVALID_REQUEST, "Only synthetic USD is supported");
    }
  }

  public static CurrencyCode usd() {
    return new CurrencyCode("USD");
  }
}
