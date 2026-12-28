package io.github.systemsdesignchallenger.scheduler.domain;

public enum JobType {
  SYNTHETIC_REPORT;

  public static JobType parse(String raw) {
    if (raw == null) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Job type is invalid");
    }
    try {
      return JobType.valueOf(raw);
    } catch (IllegalArgumentException ex) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Job type is not allowlisted");
    }
  }
}
