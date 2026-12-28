package io.github.systemsdesignchallenger.messaging.application;

public interface MessagingMetrics {
  void record(String action, String outcome);
}
