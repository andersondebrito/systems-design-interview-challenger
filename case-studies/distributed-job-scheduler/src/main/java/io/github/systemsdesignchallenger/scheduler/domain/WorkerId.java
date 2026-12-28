package io.github.systemsdesignchallenger.scheduler.domain;

public record WorkerId(String value) {
  public WorkerId {
    if (value == null || !value.matches("^[a-z][a-z0-9-]{1,31}$")) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Worker ID is invalid");
    }
  }

  public static WorkerId parse(String raw) {
    return new WorkerId(raw);
  }
}
