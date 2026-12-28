package io.github.systemsdesignchallenger.scheduler.domain;

public enum RunStatus {
  PENDING,
  RUNNING,
  SUCCEEDED,
  FAILED,
  RETRY_SCHEDULED
}
