package io.github.systemsdesignchallenger.scheduler.application;

public interface SchedulerMetrics {
  void record(String action, String outcome);

  void refreshBacklog(BacklogView backlog);
}
