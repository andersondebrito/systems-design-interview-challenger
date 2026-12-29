package io.github.systemsdesignchallenger.checkout.domain;

public record Quantity(int value) {
  public Quantity {
    if (value < 1 || value > 20) {
      throw new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "Quantity must be between 1 and 20");
    }
  }
}
