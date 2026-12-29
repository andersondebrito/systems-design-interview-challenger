package io.github.systemsdesignchallenger.payment.domain;

import java.time.Instant;
import java.util.UUID;

public record PaymentEvent(
    UUID eventId,
    String eventType,
    int eventVersion,
    UUID paymentId,
    String status,
    Instant occurredAt) {
  public static final int VERSION = 1;
  public static final String CREATED = "payment.created";
  public static final String AUTHORIZED = "payment.authorized";
  public static final String CAPTURED = "payment.captured";
  public static final String DECLINED = "payment.declined";
  public static final String UNKNOWN = "payment.unknown";
  public static final String REFUNDED = "payment.refunded";
}
