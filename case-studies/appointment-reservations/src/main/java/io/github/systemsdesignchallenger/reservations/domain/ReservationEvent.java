package io.github.systemsdesignchallenger.reservations.domain;

import java.time.Instant;
import java.util.UUID;

public record ReservationEvent(
    UUID eventId,
    String eventType,
    int eventVersion,
    Instant occurredAt,
    UUID reservationId,
    UUID slotId,
    String status) {

  public static final int VERSION = 1;
  public static final String HELD = "reservation.held";
  public static final String CONFIRMED = "reservation.confirmed";
  public static final String CANCELLED = "reservation.cancelled";
  public static final String EXPIRED = "reservation.expired";

  public ReservationEvent {
    if (eventId == null || eventType == null || occurredAt == null || reservationId == null
        || slotId == null || status == null || eventVersion < 1) {
      throw new ReservationException(ReservationException.Kind.INVALID_REQUEST, "Event is invalid");
    }
  }
}
