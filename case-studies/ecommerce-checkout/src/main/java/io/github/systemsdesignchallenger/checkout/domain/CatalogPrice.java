package io.github.systemsdesignchallenger.checkout.domain;

public final class CatalogPrice {
  private CatalogPrice() {}

  public static Money lineTotal(Money unitPrice, Quantity quantity) {
    return unitPrice.times(quantity);
  }

  public static void rejectTampered(Money serverTotal, Long clientTotalMinor) {
    if (clientTotalMinor != null && clientTotalMinor != serverTotal.minorUnits()) {
      throw new CheckoutException(CheckoutException.Kind.TAMPERED_PRICE, "Client total does not match the catalog");
    }
  }
}
