package io.github.systemsdesignchallenger.scheduler.domain;

public record OwnerId(String value) {
  public OwnerId {
    if (value == null || !value.matches("^[a-z][a-z0-9-]{1,31}$")) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Owner is invalid");
    }
  }

  public static OwnerId parse(String raw) {
    return new OwnerId(raw);
  }
}
