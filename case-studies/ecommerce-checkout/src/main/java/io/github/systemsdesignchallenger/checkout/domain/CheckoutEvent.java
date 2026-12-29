package io.github.systemsdesignchallenger.checkout.domain;

import java.time.Instant;
import java.util.UUID;

public record CheckoutEvent(
    UUID eventId,
    String eventType,
    int eventVersion,
    UUID checkoutId,
    String status,
    Instant occurredAt) {
  public static final int VERSION = 1;
  public static final String ACCEPTED = "checkout.accepted";
  public static final String RESERVED = "checkout.reserved";
  public static final String PAYMENT_PENDING = "checkout.payment_pending";
  public static final String COMPLETED = "checkout.completed";
  public static final String FAILED = "checkout.failed";
  public static final String COMPENSATING = "checkout.compensating";
  public static final String CANCELLED = "checkout.cancelled";
  public static final String RECONCILIATION_REQUIRED = "checkout.reconciliation_required";
}
