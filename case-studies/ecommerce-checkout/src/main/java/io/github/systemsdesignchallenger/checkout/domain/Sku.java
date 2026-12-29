package io.github.systemsdesignchallenger.checkout.domain;

import java.util.regex.Pattern;

public record Sku(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{0,31}$");

  public Sku {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "SKU is invalid");
    }
  }

  public static Sku parse(String value) {
    return new Sku(value);
  }
}
