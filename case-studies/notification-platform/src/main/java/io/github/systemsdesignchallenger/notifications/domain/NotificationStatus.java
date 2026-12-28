package io.github.systemsdesignchallenger.notifications.domain;

public enum NotificationStatus {
  PENDING,
  PROCESSING,
  SENT,
  RETRY_SCHEDULED,
  FAILED,
  UNKNOWN;

  public boolean terminal() {
    return this == SENT || this == FAILED || this == UNKNOWN;
  }

  public boolean deliverable() {
    return this == PENDING || this == RETRY_SCHEDULED || this == PROCESSING;
  }
}
