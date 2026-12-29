package io.github.systemsdesignchallenger.payment.application;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class PaymentIds {
  private PaymentIds() {}

  public static UUID createId(String owner, String idempotencyKey) {
    return UUID.nameUUIDFromBytes(("payment:" + owner + ":" + idempotencyKey).getBytes(StandardCharsets.UTF_8));
  }

  public static String authorizeKey(UUID paymentId) {
    return paymentId + ":authorize";
  }

  public static String captureKey(UUID paymentId) {
    return paymentId + ":capture";
  }

  public static String refundKey(UUID paymentId, int sequence) {
    return paymentId + ":refund:" + sequence;
  }
}
