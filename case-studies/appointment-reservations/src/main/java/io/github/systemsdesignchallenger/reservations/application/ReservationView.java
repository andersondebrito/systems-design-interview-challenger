package io.github.systemsdesignchallenger.reservations.application;

import io.github.systemsdesignchallenger.reservations.domain.Reservation;
import java.time.Instant;
import java.util.UUID;

public record ReservationView(
    UUID id,
    UUID slotId,
    String owner,
    String status,
    long version,
    Instant createdAt,
    Instant updatedAt,
    Instant expiresAt) {

  public static ReservationView from(Reservation reservation) {
    return new ReservationView(
        reservation.id(),
        reservation.slotId(),
        reservation.owner().value(),
        reservation.status().name(),
        reservation.version(),
        reservation.createdAt(),
        reservation.updatedAt(),
        reservation.expiresAt());
  }
}
