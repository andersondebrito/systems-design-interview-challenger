package io.github.systemsdesignchallenger.search.application;

public interface SearchMetrics {
  void record(String action, String outcome);
}
