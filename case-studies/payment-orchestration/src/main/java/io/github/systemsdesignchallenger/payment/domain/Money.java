package io.github.systemsdesignchallenger.payment.domain;

public record Money(long minorUnits) {
  public Money {
    if (minorUnits < 1 || minorUnits > 1_000_000) {
      throw new PaymentException(PaymentException.Kind.INVALID_REQUEST, "Amount must be between 1 and 1000000 minor units");
    }
  }

  public static Money ofMinor(long minorUnits) {
    return new Money(minorUnits);
  }
}
