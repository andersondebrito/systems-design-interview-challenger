package io.github.systemsdesignchallenger.reservations.domain;

public enum ReservationStatus {
  HELD,
  CONFIRMED,
  CANCELLED,
  EXPIRED;

  public boolean active() {
    return this == HELD || this == CONFIRMED;
  }
}
