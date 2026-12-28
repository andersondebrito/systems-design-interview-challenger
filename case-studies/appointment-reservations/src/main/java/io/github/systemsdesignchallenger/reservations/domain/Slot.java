package io.github.systemsdesignchallenger.reservations.domain;

import java.time.Instant;
import java.util.UUID;

public record Slot(UUID id, String resourceName, Instant startsAt, Instant endsAt) {
  public Slot {
    if (id == null || resourceName == null || startsAt == null || endsAt == null || !endsAt.isAfter(startsAt)) {
      throw new ReservationException(ReservationException.Kind.INVALID_REQUEST, "Slot is invalid");
    }
  }
}
