package io.github.systemsdesignchallenger.dispatch.application;

public interface DispatchMetrics {
  void record(String action, String outcome);
}
