package io.github.systemsdesignchallenger.reservations.application;

public interface ReservationMetrics {
  void record(String action, String outcome);
}
