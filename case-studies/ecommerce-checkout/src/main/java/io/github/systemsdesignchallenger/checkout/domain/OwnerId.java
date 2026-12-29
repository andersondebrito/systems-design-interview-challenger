package io.github.systemsdesignchallenger.checkout.domain;

import java.util.regex.Pattern;

public record OwnerId(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{0,31}$");

  public OwnerId {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "Owner is invalid");
    }
  }

  public static OwnerId parse(String value) {
    return new OwnerId(value);
  }
}
