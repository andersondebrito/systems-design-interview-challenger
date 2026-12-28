package io.github.systemsdesignchallenger.reservations.domain;

import java.time.Instant;
import java.util.UUID;

public record Reservation(
    UUID id,
    UUID slotId,
    OwnerId owner,
    ReservationStatus status,
    long version,
    Instant createdAt,
    Instant updatedAt,
    Instant expiresAt) {

  public Reservation {
    if (id == null || slotId == null || owner == null || status == null || createdAt == null
        || updatedAt == null || expiresAt == null || version < 0) {
      throw new ReservationException(ReservationException.Kind.INVALID_REQUEST, "Reservation is invalid");
    }
  }

  public static Reservation hold(UUID id, UUID slotId, OwnerId owner, Instant now, Instant expiresAt) {
    if (!expiresAt.isAfter(now)) {
      throw new ReservationException(ReservationException.Kind.INVALID_REQUEST, "Hold expiry must be in the future");
    }
    return new Reservation(id, slotId, owner, ReservationStatus.HELD, 0L, now, now, expiresAt);
  }

  public Reservation confirm(OwnerId actor, Instant now) {
    requireOwner(actor);
    if (status == ReservationStatus.CONFIRMED) {
      return this;
    }
    if (status != ReservationStatus.HELD) {
      throw illegal("Only a held reservation can be confirmed");
    }
    if (!expiresAt.isAfter(now)) {
      throw new ReservationException(ReservationException.Kind.ILLEGAL_TRANSITION, "Hold has expired");
    }
    return new Reservation(id, slotId, owner, ReservationStatus.CONFIRMED, version + 1, createdAt, now, expiresAt);
  }

  public Reservation cancel(OwnerId actor, Instant now) {
    requireOwner(actor);
    if (status == ReservationStatus.CANCELLED) {
      return this;
    }
    if (status != ReservationStatus.HELD && status != ReservationStatus.CONFIRMED) {
      throw illegal("Only a held or confirmed reservation can be cancelled");
    }
    return new Reservation(id, slotId, owner, ReservationStatus.CANCELLED, version + 1, createdAt, now, expiresAt);
  }

  public Reservation expire(Instant now) {
    if (status == ReservationStatus.EXPIRED) {
      return this;
    }
    if (status != ReservationStatus.HELD) {
      throw illegal("Only a held reservation can expire");
    }
    if (expiresAt.isAfter(now)) {
      throw illegal("Hold has not expired");
    }
    return new Reservation(id, slotId, owner, ReservationStatus.EXPIRED, version + 1, createdAt, now, expiresAt);
  }

  public boolean ownedBy(OwnerId actor) {
    return owner.equals(actor);
  }

  private void requireOwner(OwnerId actor) {
    if (!ownedBy(actor)) {
      throw new ReservationException(ReservationException.Kind.FORBIDDEN, "Reservation belongs to another owner");
    }
  }

  private static ReservationException illegal(String message) {
    return new ReservationException(ReservationException.Kind.ILLEGAL_TRANSITION, message);
  }
}
