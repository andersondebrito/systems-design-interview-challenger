package io.github.systemsdesignchallenger.dispatch.domain;

public enum RideStatus {
  REQUESTED,
  OFFERED,
  ASSIGNED,
  COMPLETED,
  CANCELLED,
  EXPIRED;

  public boolean terminal() {
    return this == COMPLETED || this == CANCELLED || this == EXPIRED;
  }
}
