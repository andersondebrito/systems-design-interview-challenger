package io.github.systemsdesignchallenger.checkout.domain;

public record Money(long minorUnits) {
  public Money {
    if (minorUnits < 0) {
      throw new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "Amount cannot be negative");
    }
  }

  public static Money ofMinor(long minorUnits) {
    return new Money(minorUnits);
  }

  public Money plus(Money other) {
    try {
      return new Money(Math.addExact(minorUnits, other.minorUnits));
    } catch (ArithmeticException ex) {
      throw new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "Amount overflow");
    }
  }

  public Money times(Quantity quantity) {
    try {
      return new Money(Math.multiplyExact(minorUnits, quantity.value()));
    } catch (ArithmeticException ex) {
      throw new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "Amount overflow");
    }
  }
}
