package io.github.systemsdesignchallenger.scheduler.domain;

import java.time.Instant;

public record Occurrence(int number, Instant scheduledFor) {
  public Occurrence {
    if (number < 1 || scheduledFor == null) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Occurrence is invalid");
    }
  }
}
