package io.github.systemsdesignchallenger.analytics.application;

public interface AnalyticsMetrics {
  void record(String action, String outcome);

  void recordProcessing(long nanos);

  void setUnpublished(int unpublished);
}
