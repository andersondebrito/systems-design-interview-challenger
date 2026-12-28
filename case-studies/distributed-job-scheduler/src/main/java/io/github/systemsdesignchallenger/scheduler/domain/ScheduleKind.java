package io.github.systemsdesignchallenger.scheduler.domain;

public enum ScheduleKind {
  ONE_TIME,
  FIXED_INTERVAL;

  public static ScheduleKind parse(String raw) {
    if (raw == null) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Schedule kind is invalid");
    }
    try {
      return ScheduleKind.valueOf(raw);
    } catch (IllegalArgumentException ex) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Schedule kind is invalid");
    }
  }
}
