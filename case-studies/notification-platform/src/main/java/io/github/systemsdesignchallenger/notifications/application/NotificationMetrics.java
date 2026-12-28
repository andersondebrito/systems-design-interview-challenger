package io.github.systemsdesignchallenger.notifications.application;

public interface NotificationMetrics {
  void record(String action, String outcome);

  void backlog(String status, int count);
}
