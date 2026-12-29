package io.github.systemsdesignchallenger.recruitment.domain;

public final class RecruitmentEvent {
  public static final String JOB_CREATED = "job.created";
  public static final String APPLICATION_STATUS_CHANGED = "application.status_changed";
  public static final int VERSION = 1;

  private RecruitmentEvent() {}
}
