package io.github.systemsdesignchallenger.checkout.application;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class SagaIds {
  private SagaIds() {}

  public static UUID reserve(UUID checkoutId) {
    return UUID.nameUUIDFromBytes(("reserve:" + checkoutId).getBytes(StandardCharsets.UTF_8));
  }

  public static UUID charge(UUID checkoutId) {
    return UUID.nameUUIDFromBytes(("charge:" + checkoutId).getBytes(StandardCharsets.UTF_8));
  }
}
