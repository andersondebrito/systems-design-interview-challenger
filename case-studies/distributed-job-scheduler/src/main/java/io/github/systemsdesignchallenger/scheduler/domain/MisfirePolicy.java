package io.github.systemsdesignchallenger.scheduler.domain;

public enum MisfirePolicy {
  COALESCE,
  CATCH_UP;

  public static MisfirePolicy parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return COALESCE;
    }
    try {
      return MisfirePolicy.valueOf(raw);
    } catch (IllegalArgumentException ex) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Misfire policy is invalid");
    }
  }
}
