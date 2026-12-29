package io.github.systemsdesignchallenger.rag.application;

public interface RagMetrics {
  void record(String action, String outcome);
}
